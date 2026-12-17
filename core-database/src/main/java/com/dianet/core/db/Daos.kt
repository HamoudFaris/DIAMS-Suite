package com.dianet.core.db

import android.database.Cursor
import androidx.room.*
import kotlinx.coroutines.flow.Flow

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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
interface BatchAndVoucherDao {
    @Query("SELECT * FROM voucher_batches ORDER BY createdAt DESC")
    fun observeBatches(): Flow<List<VoucherBatchEntity>>

    @Query("SELECT * FROM voucher_batches ORDER BY createdAt DESC")
    fun cursorAllBatches(): Cursor

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: VoucherBatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVouchers(vouchers: List<PrintedVoucherEntity>)

    @Query("SELECT * FROM printed_vouchers WHERE batchId = :batchId ORDER BY id ASC")
    suspend fun getVouchersByBatch(batchId: Long): List<PrintedVoucherEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeletedVouchers(items: List<DeletedVoucherEntity>)

    @Query("SELECT * FROM deleted_vouchers_archive ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<DeletedVoucherEntity>>

    @Query("SELECT * FROM deleted_vouchers_archive ORDER BY deletedAt DESC")
    fun cursorAllDeleted(): Cursor

    @Query("UPDATE deleted_vouchers_archive SET restoredToRouter = 1 WHERE id IN (:ids)")
    suspend fun markRestored(ids: List<Long>)
}

@Dao
interface SalesArchiveDao {
    @Query("SELECT * FROM daily_sales_archive ORDER BY dateKey DESC")
    fun observeAll(): Flow<List<DailySalesArchiveEntity>>

    @Query("SELECT * FROM daily_sales_archive ORDER BY dateKey DESC")
    fun cursorAllSales(): Cursor

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DailySalesArchiveEntity): Long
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