package com.dianet.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RouterLoginHistoryEntity::class,
        PointOfSaleEntity::class,
        PrintTemplateEntity::class,
        VoucherBatchEntity::class,
        PrintedVoucherEntity::class,
        DeletedVoucherEntity::class,
        DailySalesArchiveEntity::class,
        BroadbandAutomationConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DiaCoreDatabase : RoomDatabase() {
    abstract fun loginHistoryDao(): LoginHistoryDao
    abstract fun posDao(): PosDao
    abstract fun printTemplateDao(): PrintTemplateDao
    abstract fun batchAndVoucherDao(): BatchAndVoucherDao
    abstract fun salesArchiveDao(): SalesArchiveDao
    abstract fun broadbandAutomationDao(): BroadbandAutomationDao

    companion object {
        @Volatile private var INSTANCE: DiaCoreDatabase? = null

        fun getInstance(context: Context): DiaCoreDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DiaCoreDatabase::class.java,
                    "dianet_core_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}