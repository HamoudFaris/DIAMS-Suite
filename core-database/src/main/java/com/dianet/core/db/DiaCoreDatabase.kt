package com.dianet.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.InvalidationTracker
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Owned by DiaUMS MOBILE (network-print). Other apps read it only through DiaCoreContentProvider.
 *
 * UPDATE POLICY (never lose data): when the schema changes, increase [version], add a Migration to
 * [MIGRATIONS] and commit the generated schema json from core-database/schemas. The builder
 * intentionally does NOT use fallbackToDestructiveMigration().
 */
@Database(
    entities = [
        RouterLoginHistoryEntity::class, PointOfSaleEntity::class, PrintTemplateEntity::class,
        CardBatchEntity::class, BatchCardEntity::class, PrintJobEntity::class,
        ExpiredCardEntity::class, DeletedCardEntity::class, CardSaleEntity::class,
        DailySalesArchiveEntity::class, OperationLogEntity::class, BroadbandAutomationConfigEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DiaCoreDatabase : RoomDatabase() {
    abstract fun loginHistoryDao(): LoginHistoryDao
    abstract fun posDao(): PosDao
    abstract fun printTemplateDao(): PrintTemplateDao
    abstract fun batchDao(): BatchDao
    abstract fun archiveDao(): ArchiveDao
    abstract fun salesDao(): SalesDao
    abstract fun logDao(): LogDao
    abstract fun broadbandDao(): BroadbandAutomationDao

    companion object {
        const val DB_NAME = "diams_core.db"

        /** Add migrations here, e.g. MIGRATION_1_2. */
        val MIGRATIONS: Array<Migration> = arrayOf()

        @Volatile private var instance: DiaCoreDatabase? = null

        fun getInstance(context: Context): DiaCoreDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(app: Context): DiaCoreDatabase {
            val db = Room.databaseBuilder(app, DiaCoreDatabase::class.java, DB_NAME)
                .addMigrations(*MIGRATIONS)
                .build()
            // Let other apps know (ContentObserver) whenever a table changes.
            val tables = DiaCoreContract.READABLE_TABLES.toTypedArray()
            db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(tables) {
                override fun onInvalidated(tables: Set<String>) {
                    tables.forEach { t ->
                        try { app.contentResolver.notifyChange(DiaCoreContract.uri(t), null) } catch (_: Exception) {}
                    }
                }
            })
            return db
        }
    }
}
