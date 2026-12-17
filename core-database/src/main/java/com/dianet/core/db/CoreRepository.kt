package com.dianet.core.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CoreRepository(private val context: Context) {
    val db: DiaCoreDatabase = DiaCoreDatabase.getInstance(context)

    suspend fun savePrintedBatch(
        batch: VoucherBatchEntity,
        vouchers: List<PrintedVoucherEntity>
    ): Long = withContext(Dispatchers.IO) {
        val batchId = db.batchAndVoucherDao().insertBatch(batch)
        db.batchAndVoucherDao().insertVouchers(vouchers.map { it.copy(batchId = batchId) })
        context.contentResolver.notifyChange(DiaCoreContentProvider.URI_BATCHES, null)
        batchId
    }

    suspend fun archiveDeletedVouchers(items: List<DeletedVoucherEntity>) = withContext(Dispatchers.IO) {
        db.batchAndVoucherDao().insertDeletedVouchers(items)
        context.contentResolver.notifyChange(DiaCoreContentProvider.URI_DELETED, null)
    }

    suspend fun readSharedBatchesCountSafely(): Int = withContext(Dispatchers.IO) {
        return@withContext try {
            context.contentResolver.query(DiaCoreContentProvider.URI_BATCHES, null, null, null, null)?.use {
                it.count
            } ?: db.batchAndVoucherDao().cursorAllBatches().use { it.count }
        } catch (_: SecurityException) {
            db.batchAndVoucherDao().cursorAllBatches().use { it.count }
        } catch (_: Exception) {
            db.batchAndVoucherDao().cursorAllBatches().use { it.count }
        }
    }
}