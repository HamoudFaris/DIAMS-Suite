package com.dianet.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class CardPriceRow(
    val username: String,
    val batchId: Long,
    val priceCents: Long,
    val profileName: String,
    val posName: String?,
    val kind: String
)

@Dao
interface LoginHistoryDao {
    @Query("SELECT * FROM router_login_history ORDER BY lastUsedAt DESC")
    fun observeAll(): Flow<List<RouterLoginHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RouterLoginHistoryEntity): Long

    @Query("DELETE FROM router_login_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PosDao {
    @Query("SELECT * FROM points_of_sale ORDER BY id DESC")
    fun observeAll(): Flow<List<PointOfSaleEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: PointOfSaleEntity): Long

    @Query("DELETE FROM points_of_sale WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PrintTemplateDao {
    @Query("SELECT * FROM print_templates ORDER BY id DESC")
    fun observeAll(): Flow<List<PrintTemplateEntity>>

    @Query("SELECT * FROM print_templates")
    suspend fun getAllOnce(): List<PrintTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PrintTemplateEntity): Long

    @Query("DELETE FROM print_templates WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BatchDao {
    @Insert
    suspend fun insertBatch(batch: CardBatchEntity): Long

    @Insert
    suspend fun insertCards(cards: List<BatchCardEntity>)

    @Update
    suspend fun updateBatch(batch: CardBatchEntity)

    @Query("SELECT * FROM card_batches ORDER BY createdAt DESC")
    fun observeBatches(): Flow<List<CardBatchEntity>>

    @Query("SELECT * FROM card_batches WHERE status IN ('GENERATED','ADDING','INCOMPLETE') ORDER BY createdAt DESC")
    fun observeIncomplete(): Flow<List<CardBatchEntity>>

    @Query("SELECT * FROM card_batches WHERE id = :id")
    suspend fun getBatch(id: Long): CardBatchEntity?

    @Query("SELECT * FROM batch_cards WHERE batchId = :batchId ORDER BY id ASC")
    suspend fun getCards(batchId: Long): List<BatchCardEntity>

    @Query("SELECT * FROM batch_cards WHERE batchId = :batchId ORDER BY id ASC")
    fun observeCards(batchId: Long): Flow<List<BatchCardEntity>>

    @Query("UPDATE batch_cards SET status = :status, error = :error, routerId = :routerId, addedAt = :addedAt WHERE id = :cardId")
    suspend fun updateCardState(cardId: Long, status: String, error: String, routerId: String, addedAt: Long?)

    @Query("UPDATE batch_cards SET username = :username, password = :password, status = 'PENDING', error = '' WHERE id = :cardId AND status IN ('PENDING','FAILED')")
    suspend fun replaceCardCodes(cardId: Long, username: String, password: String)

    @Query("UPDATE batch_cards SET printCount = printCount + 1 WHERE batchId = :batchId AND status = 'ADDED'")
    suspend fun markBatchPrinted(batchId: Long)

    @Query("SELECT COUNT(*) FROM batch_cards WHERE batchId = :batchId AND status = :status")
    suspend fun countByStatus(batchId: Long, status: String): Int

    @Query(
        "UPDATE card_batches SET addedCount = :added, failedCount = :failed, status = :status, " +
            "updatedAt = :now, completedAt = :completedAt WHERE id = :id"
    )
    suspend fun updateCounters(id: Long, added: Int, failed: Int, status: String, now: Long, completedAt: Long?)

    @Query("UPDATE card_batches SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, now: Long)

    @Query("UPDATE card_batches SET accountingStatus = :status, accountingNote = :note, updatedAt = :now WHERE id = :id")
    suspend fun setAccounting(id: Long, status: String, note: String, now: Long)

    @Query("SELECT username FROM batch_cards UNION SELECT username FROM expired_cards_archive UNION SELECT username FROM deleted_cards_archive")
    suspend fun allKnownUsernames(): List<String>

    @Query(
        "SELECT c.username AS username, b.id AS batchId, b.priceCents AS priceCents, b.profileName AS profileName, b.posName AS posName, b.kind AS kind " +
            "FROM batch_cards c JOIN card_batches b ON b.id = c.batchId " +
            "WHERE c.status IN ('ADDED','USER_ADDED','ACTIVATING','UNVERIFIED') ORDER BY c.id ASC"
    )
    suspend fun cardPriceRows(): List<CardPriceRow>

    @Query("SELECT * FROM batch_cards WHERE username = :username ORDER BY id DESC LIMIT 1")
    suspend fun latestCardByUsername(username: String): BatchCardEntity?

    @Insert
    suspend fun insertPrintJob(job: PrintJobEntity): Long

    @Query("SELECT * FROM print_jobs ORDER BY printedAt DESC LIMIT 300")
    fun observePrintJobs(): Flow<List<PrintJobEntity>>
}

@Dao
interface ArchiveDao {
    @Insert
    suspend fun insertExpired(items: List<ExpiredCardEntity>): List<Long>

    @Insert
    suspend fun insertDeleted(items: List<DeletedCardEntity>): List<Long>

    @Query("UPDATE expired_cards_archive SET removalStatus = 'REMOVED' WHERE id = :id")
    suspend fun markExpiredRemoved(id: Long)

    @Query("UPDATE deleted_cards_archive SET removalStatus = 'REMOVED' WHERE id = :id")
    suspend fun markDeletedRemoved(id: Long)

    @Query("UPDATE expired_cards_archive SET removalStatus = :status WHERE id = :id")
    suspend fun setExpiredRemoval(id: Long, status: String)

    @Query("UPDATE deleted_cards_archive SET removalStatus = :status WHERE id = :id")
    suspend fun setDeletedRemoval(id: Long, status: String)

    @Query("SELECT * FROM expired_cards_archive ORDER BY archivedAt DESC")
    fun observeExpired(): Flow<List<ExpiredCardEntity>>

    @Query("SELECT * FROM deleted_cards_archive ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<DeletedCardEntity>>

    @Query("SELECT * FROM expired_cards_archive WHERE id IN (:ids)")
    suspend fun getExpired(ids: List<Long>): List<ExpiredCardEntity>

    @Query("SELECT * FROM deleted_cards_archive WHERE id IN (:ids)")
    suspend fun getDeleted(ids: List<Long>): List<DeletedCardEntity>

    @Query("UPDATE expired_cards_archive SET restoredAt = :ts WHERE id IN (:ids)")
    suspend fun markExpiredRestored(ids: List<Long>, ts: Long)

    @Query("UPDATE deleted_cards_archive SET restoredAt = :ts WHERE id IN (:ids)")
    suspend fun markDeletedRestored(ids: List<Long>, ts: Long)

    @Query("UPDATE expired_cards_archive SET disposition = :d, dispositionNote = :note WHERE id IN (:ids)")
    suspend fun setExpiredDisposition(ids: List<Long>, d: String, note: String)

    @Query("UPDATE deleted_cards_archive SET disposition = :d, dispositionNote = :note WHERE id IN (:ids)")
    suspend fun setDeletedDisposition(ids: List<Long>, d: String, note: String)

    @Query("UPDATE expired_cards_archive SET restoredAt = :ts WHERE username IN (:names) AND restoredAt IS NULL AND removalStatus = 'REMOVED'")
    suspend fun markExpiredRestoredByNames(names: List<String>, ts: Long)

    @Query("UPDATE deleted_cards_archive SET restoredAt = :ts WHERE username IN (:names) AND restoredAt IS NULL AND removalStatus = 'REMOVED'")
    suspend fun markDeletedRestoredByNames(names: List<String>, ts: Long)

    @Query("SELECT * FROM expired_cards_archive WHERE removalStatus = 'PENDING'")
    suspend fun pendingExpired(): List<ExpiredCardEntity>

    @Query("SELECT * FROM deleted_cards_archive WHERE removalStatus = 'PENDING'")
    suspend fun pendingDeleted(): List<DeletedCardEntity>

    @Query("SELECT COUNT(*) FROM expired_cards_archive WHERE removalStatus = 'PENDING'")
    suspend fun countPendingExpired(): Int

    @Query("SELECT COUNT(*) FROM deleted_cards_archive WHERE removalStatus = 'PENDING'")
    suspend fun countPendingDeleted(): Int
}

@Dao
interface SalesDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSales(items: List<CardSaleEntity>)

    @Query("SELECT * FROM card_sales WHERE firstUseAt BETWEEN :from AND :to ORDER BY firstUseAt ASC")
    suspend fun salesBetween(from: Long, to: Long): List<CardSaleEntity>

    @Query("SELECT DISTINCT lower(username) FROM card_sales")
    suspend fun allSaleUsernames(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaily(item: DailySalesArchiveEntity): Long

    @Query("SELECT * FROM daily_sales_archive ORDER BY dateKey DESC")
    fun observeDaily(): Flow<List<DailySalesArchiveEntity>>
}

@Dao
interface LogDao {
    @Insert
    suspend fun insert(item: OperationLogEntity): Long

    @Query("SELECT * FROM operation_log ORDER BY createdAt DESC LIMIT 500")
    fun observeRecent(): Flow<List<OperationLogEntity>>
}

@Dao
interface BroadbandAutomationDao {
    @Query("SELECT * FROM broadband_automation_config WHERE id = 1")
    fun observeConfig(): Flow<BroadbandAutomationConfigEntity?>

    @Query("SELECT * FROM broadband_automation_config WHERE id = 1")
    suspend fun getOnce(): BroadbandAutomationConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(config: BroadbandAutomationConfigEntity)
}
