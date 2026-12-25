package com.dianet.core.db

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** All reads/writes of DiaUMS MOBILE's database. Every multi-row change runs in ONE transaction. */
class CoreRepository(private val context: Context) {

    val db: DiaCoreDatabase = DiaCoreDatabase.getInstance(context)

    // ------------------------------------------------------------ logins / pos / templates

    fun observeLogins(): Flow<List<RouterLoginHistoryEntity>> = db.loginHistoryDao().observeAll()

    suspend fun saveLogin(label: String, host: String, port: Int, user: String, passwordPlain: String, loadUm: Boolean) {
        db.loginHistoryDao().upsert(
            RouterLoginHistoryEntity(
                label = label.ifBlank { host }, host = host, apiPort = port, username = user,
                passwordEnc = SecretBox.encrypt(passwordPlain), loadUserManagerDefault = loadUm
            )
        )
    }

    fun loginPassword(item: RouterLoginHistoryEntity): String = SecretBox.decrypt(item.passwordEnc)
    suspend fun deleteLogin(id: Long) = db.loginHistoryDao().deleteById(id)

    fun observePos(): Flow<List<PointOfSaleEntity>> = db.posDao().observeAll()
    suspend fun addPos(name: String, notes: String = "") { db.posDao().insert(PointOfSaleEntity(name = name.trim(), notes = notes)) }
    suspend fun deletePos(id: Long) = db.posDao().deleteById(id)

    fun observeTemplates(): Flow<List<PrintTemplateEntity>> = db.printTemplateDao().observeAll()
    suspend fun templatesOnce(): List<PrintTemplateEntity> = db.printTemplateDao().getAllOnce()
    suspend fun saveTemplate(t: PrintTemplateEntity): Long = db.printTemplateDao().upsert(t)
    suspend fun deleteTemplate(id: Long) = db.printTemplateDao().deleteById(id)

    // ------------------------------------------------------------ batches (write-ahead)

    fun newBatchUid(): String = UUID.randomUUID().toString()

    /** Saves the batch and ALL its generated cards (status PENDING) before anything is sent to the router. */
    /** cards = Triple(username, password, profileOverride). */
    suspend fun createBatch(batch: CardBatchEntity, cards: List<Triple<String, String, String>>): Long =
        db.withTransaction {
            val id = db.batchDao().insertBatch(batch)
            db.batchDao().insertCards(cards.map { (u, p, o) -> BatchCardEntity(batchId = id, username = u, password = p, profileOverride = o) })
            db.logDao().insert(OperationLogEntity(type = "BATCH_CREATED", summary = "دفعة ${batch.profileName} × ${cards.size}", detail = batch.batchUid))
            id
        }

    fun observeBatches(): Flow<List<CardBatchEntity>> = db.batchDao().observeBatches()
    fun observeIncomplete(): Flow<List<CardBatchEntity>> = db.batchDao().observeIncomplete()
    suspend fun batch(id: Long): CardBatchEntity? = db.batchDao().getBatch(id)
    suspend fun cards(batchId: Long): List<BatchCardEntity> = db.batchDao().getCards(batchId)
    fun observeCards(batchId: Long): Flow<List<BatchCardEntity>> = db.batchDao().observeCards(batchId)

    /** Persist the result of ONE card immediately (so a crash/disconnect never loses the information). */
    suspend fun markCard(cardId: Long, status: String, error: String = "", routerId: String = "") {
        val at = if (status == DiaCoreContract.CARD_ADDED) System.currentTimeMillis() else null
        db.batchDao().updateCardState(cardId, status, error, routerId, at)
    }

    suspend fun replaceCardCodes(cardId: Long, username: String, password: String) =
        db.batchDao().replaceCardCodes(cardId, username, password)

    /** Recomputes counters and status of a batch from its cards. */
    suspend fun recomputeBatch(batchId: Long): CardBatchEntity? {
        val b = db.batchDao().getBatch(batchId) ?: return null
        val added = db.batchDao().countByStatus(batchId, DiaCoreContract.CARD_ADDED)
        val failed = db.batchDao().countByStatus(batchId, DiaCoreContract.CARD_FAILED) +
            db.batchDao().countByStatus(batchId, DiaCoreContract.CARD_UNVERIFIED) +
            db.batchDao().countByStatus(batchId, DiaCoreContract.CARD_ACTIVATING)
        val total = b.requestedCount
        val status = when {
            b.status == DiaCoreContract.BATCH_CANCELLED -> DiaCoreContract.BATCH_CANCELLED
            added == total -> DiaCoreContract.BATCH_COMPLETE
            added == 0 && failed == 0 && db.batchDao().countByStatus(batchId, DiaCoreContract.CARD_USER_ADDED) == 0 -> DiaCoreContract.BATCH_GENERATED
            else -> DiaCoreContract.BATCH_INCOMPLETE
        }
        val now = System.currentTimeMillis()
        db.batchDao().updateCounters(batchId, added, failed, status, now, if (status == DiaCoreContract.BATCH_COMPLETE) (b.completedAt ?: now) else null)
        return db.batchDao().getBatch(batchId)
    }

    suspend fun setBatchStatus(id: Long, status: String) = db.batchDao().setStatus(id, status, System.currentTimeMillis())

    suspend fun allKnownUsernames(): Set<String> = db.batchDao().allKnownUsernames().map { it.lowercase() }.toHashSet()

    suspend fun recordPrint(batchId: Long?, fileName: String, path: String, count: Int, template: String, source: String) {
        db.withTransaction {
            db.batchDao().insertPrintJob(PrintJobEntity(batchId = batchId, pdfFileName = fileName, pdfPath = path, cardCount = count, templateName = template, source = source))
            if (batchId != null) db.batchDao().markBatchPrinted(batchId)
            db.logDao().insert(OperationLogEntity(type = "PRINT", summary = "طباعة $count كرت", detail = fileName))
        }
    }

    fun observePrintJobs(): Flow<List<PrintJobEntity>> = db.batchDao().observePrintJobs()

    // ------------------------------------------------------------ archives (write-ahead, then confirm)

    /** Archive BEFORE removing from the router. Returns the archive ids in the same order. */
    suspend fun archiveExpired(items: List<ExpiredCardEntity>): List<Long> = db.withTransaction {
        val ids = db.archiveDao().insertExpired(items)
        db.logDao().insert(OperationLogEntity(type = "ARCHIVE_EXPIRED", summary = "أرشفة ${items.size} كرت منتهٍ", detail = ""))
        ids
    }

    suspend fun archiveDeleted(items: List<DeletedCardEntity>): List<Long> = db.withTransaction {
        val ids = db.archiveDao().insertDeleted(items)
        db.logDao().insert(OperationLogEntity(type = "ARCHIVE_DELETED", summary = "أرشفة ${items.size} كرت محذوف", detail = items.firstOrNull()?.reason.orEmpty()))
        ids
    }

    suspend fun markExpiredRemoved(id: Long) = db.archiveDao().markExpiredRemoved(id)
    suspend fun markDeletedRemoved(id: Long) = db.archiveDao().markDeletedRemoved(id)
    suspend fun setExpiredRemoval(id: Long, status: String) = db.archiveDao().setExpiredRemoval(id, status)
    suspend fun setDeletedRemoval(id: Long, status: String) = db.archiveDao().setDeletedRemoval(id, status)
    fun observeExpired(): Flow<List<ExpiredCardEntity>> = db.archiveDao().observeExpired()
    fun observeDeleted(): Flow<List<DeletedCardEntity>> = db.archiveDao().observeDeleted()
    suspend fun expiredByIds(ids: List<Long>): List<ExpiredCardEntity> = ids.chunked(500).flatMap { db.archiveDao().getExpired(it) }
    suspend fun deletedByIds(ids: List<Long>): List<DeletedCardEntity> = ids.chunked(500).flatMap { db.archiveDao().getDeleted(it) }
    suspend fun markExpiredRestored(ids: List<Long>) = ids.chunked(500).forEach { db.archiveDao().markExpiredRestored(it, System.currentTimeMillis()) }
    suspend fun markDeletedRestored(ids: List<Long>) = ids.chunked(500).forEach { db.archiveDao().markDeletedRestored(it, System.currentTimeMillis()) }
    suspend fun markArchivesRestoredByNames(names: List<String>) {
        val now = System.currentTimeMillis()
        names.chunked(500).forEach { db.archiveDao().markExpiredRestoredByNames(it, now); db.archiveDao().markDeletedRestoredByNames(it, now) }
    }
    suspend fun pendingExpired(): List<ExpiredCardEntity> = db.archiveDao().pendingExpired()
    suspend fun pendingDeleted(): List<DeletedCardEntity> = db.archiveDao().pendingDeleted()
    suspend fun pendingRemovalCount(): Int = db.archiveDao().countPendingExpired() + db.archiveDao().countPendingDeleted()

    // ------------------------------------------------------------ sales

    suspend fun cardPriceMap(): Map<String, CardPriceRow> {
        val m = HashMap<String, CardPriceRow>()
        for (r in db.batchDao().cardPriceRows()) {
            val k = r.username.lowercase()
            // later batches win, but a RESTORE batch (price 0) never replaces the original sale price
            if (r.kind == DiaCoreContract.KIND_RESTORE && m.containsKey(k)) continue
            m[k] = r
        }
        return m
    }

    suspend fun existingSaleUsernames(): Set<String> = db.salesDao().allSaleUsernames().toHashSet()
    suspend fun recordSales(items: List<CardSaleEntity>) { items.chunked(400).forEach { db.salesDao().insertSales(it) } }
    suspend fun salesBetween(from: Long, to: Long): List<CardSaleEntity> = db.salesDao().salesBetween(from, to)
    suspend fun saveDaily(item: DailySalesArchiveEntity) { db.salesDao().upsertDaily(item) }
    fun observeDaily(): Flow<List<DailySalesArchiveEntity>> = db.salesDao().observeDaily()

    // ------------------------------------------------------------ log / settings

    suspend fun log(type: String, summary: String, detail: String = "") {
        try { db.logDao().insert(OperationLogEntity(type = type, summary = summary, detail = detail)) } catch (_: Exception) {}
    }
    fun observeLog(): Flow<List<OperationLogEntity>> = db.logDao().observeRecent()

    fun observeBroadband(): Flow<BroadbandAutomationConfigEntity?> = db.broadbandDao().observeConfig()
    suspend fun broadbandOnce(): BroadbandAutomationConfigEntity? = db.broadbandDao().getOnce()
    suspend fun saveBroadband(c: BroadbandAutomationConfigEntity) = db.broadbandDao().save(c)

    // ------------------------------------------------------------ backup

    /** Copies the database file to <app files>/backups. Returns the copy. */
    suspend fun exportBackup(): File = withContext(Dispatchers.IO) {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        val src = context.getDatabasePath(DiaCoreDatabase.DB_NAME)
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dst = File(dir, "diams_core_$stamp.db")
        src.copyTo(dst, overwrite = false)
        dst
    }
}
