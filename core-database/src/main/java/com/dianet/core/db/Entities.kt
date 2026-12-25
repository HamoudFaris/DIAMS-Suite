package com.dianet.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "router_login_history", indices = [Index(value = ["host", "apiPort", "username"], unique = true)])
data class RouterLoginHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val host: String,
    val apiPort: Int = 8728,
    val username: String,
    /** Encrypted with the Android Keystore (see SecretBox). Never plain text. */
    val passwordEnc: String,
    val loadUserManagerDefault: Boolean = true,
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "points_of_sale", indices = [Index(value = ["name"], unique = true)])
data class PointOfSaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "print_templates")
data class PrintTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateName: String,
    val linkedProfileName: String,
    val defaultCardCount: Int = 12,
    val usernameLength: Int = 8,
    val passwordLength: Int = 8,
    val matchUserAndPass: Boolean = true,
    val columns: Int = 4,
    val rows: Int = 18,
    val outerMarginMm: Float = 2.0f,
    val horizontalGapMm: Float = 1.0f,
    val verticalGapMm: Float = 1.0f,
    /** Font size in PDF points. */
    val fontSizeSp: Float = 9.0f,
    val textColorHex: String = "#0F172A",
    val userOffsetXPercent: Float = 12f,
    val userOffsetYPercent: Float = 45f,
    val passOffsetXPercent: Float = 12f,
    val passOffsetYPercent: Float = 70f,
    val posOffsetXPercent: Float = 8f,
    val posOffsetYPercent: Float = 90f,
    /** QR position (percent of the card, top-left corner of the QR square). */
    val qrOffsetXPercent: Float = 70f,
    val qrOffsetYPercent: Float = 20f,
    /** QR side length in millimetres. It is always clamped to fit inside the card. */
    val qrSizeMm: Float = 12f,
    val showPassword: Boolean = false,
    val showQrCode: Boolean = true,
    val showPosName: Boolean = true,
    val qrBaseUrl: String = "http://d.net/login?username=",
    val backgroundImageUri: String? = null
)

/** One add-operation (generation + adding to the router + printing history). */
@Entity(
    tableName = "card_batches",
    indices = [Index(value = ["batchUid"], unique = true), Index("status"), Index("createdAt")]
)
data class CardBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchUid: String,
    val kind: String = DiaCoreContract.KIND_UM,
    val profileName: String,
    /** Price per card in minor units (price * 100), captured when the batch was created. */
    val priceCents: Long,
    val requestedCount: Int,
    val addedCount: Int = 0,
    val failedCount: Int = 0,
    val prefix: String = "",
    val posName: String? = null,
    val customer: String = "admin",
    val sharedUsers: Int = 1,
    val bindMac: Boolean = false,
    /** Hotspot batches only. */
    val limitUptimeSec: Long = 0,
    val limitBytes: Long = 0,
    val hotspotServer: String = "",
    val routerIdentity: String = "",
    val status: String = DiaCoreContract.BATCH_GENERATED,
    val accountingStatus: String = DiaCoreContract.ACC_PENDING,
    val accountingNote: String = "",
    val distributorName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "batch_cards",
    foreignKeys = [ForeignKey(
        entity = CardBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("batchId"), Index("username"), Index(value = ["batchId", "username"], unique = true)]
)
data class BatchCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val username: String,
    val password: String,
    val status: String = DiaCoreContract.CARD_PENDING,
    val error: String = "",
    val routerId: String = "",
    val addedAt: Long? = null,
    val printCount: Int = 0,
    /** Restore batches: the profile to activate for THIS card (original or remaining-balance profile). */
    val profileOverride: String = ""
)

/** Every PDF print (separate table: one batch can be printed many times). */
@Entity(
    tableName = "print_jobs",
    foreignKeys = [ForeignKey(
        entity = CardBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [Index("batchId")]
)
data class PrintJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long?,
    val pdfFileName: String,
    val pdfPath: String,
    val cardCount: Int,
    val templateName: String,
    val source: String,
    val printedAt: Long = System.currentTimeMillis()
)

/** Cards that ended by validity / data / time. Snapshot of what was left on the card when archived. */
@Entity(tableName = "expired_cards_archive", indices = [Index("username"), Index("category"), Index("removalStatus")])
data class ExpiredCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val password: String,
    val profileName: String,
    val priceCents: Long,
    val posName: String?,
    val batchId: Long?,
    val category: String,
    val usedBytes: Long,
    val limitBytes: Long,
    val remainingBytes: Long,
    val uptimeUsedSec: Long,
    val uptimeLimitSec: Long,
    val remainingUptimeSec: Long,
    val validitySec: Long,
    val firstUseAt: Long?,
    val kind: String = DiaCoreContract.KIND_UM,
    val removalStatus: String = DiaCoreContract.REMOVAL_PENDING,
    val disposition: String = DiaCoreContract.DISP_UNDECIDED,
    val dispositionNote: String = "",
    val restoredAt: Long? = null,
    val archivedAt: Long = System.currentTimeMillis()
)

/** Cards removed manually / by cleanup / rolled back. Restorable. */
@Entity(tableName = "deleted_cards_archive", indices = [Index("username"), Index("reason"), Index("removalStatus")])
data class DeletedCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val password: String,
    val profileName: String,
    val priceCents: Long,
    val posName: String?,
    val batchId: Long?,
    val reason: String,
    val usedBytes: Long,
    val limitBytes: Long,
    val remainingBytes: Long,
    val uptimeUsedSec: Long,
    val uptimeLimitSec: Long,
    val remainingUptimeSec: Long,
    val validitySec: Long,
    val firstUseAt: Long?,
    val wasUsed: Boolean,
    val kind: String = DiaCoreContract.KIND_UM,
    val removalStatus: String = DiaCoreContract.REMOVAL_PENDING,
    val disposition: String = DiaCoreContract.DISP_UNDECIDED,
    val dispositionNote: String = "",
    val restoredAt: Long? = null,
    val deletedAt: Long = System.currentTimeMillis()
)

/** Sales ledger: one row per card at the moment its first use was seen. Idempotent (unique key). */
@Entity(tableName = "card_sales", indices = [Index(value = ["username", "firstUseAt"], unique = true), Index("firstUseAt")])
data class CardSaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val batchId: Long?,
    val profileName: String,
    val priceCents: Long,
    /** BATCH = price captured when the batch was created (reliable); PROFILE = current profile price (fallback). */
    val priceSource: String,
    val posName: String?,
    val firstUseAt: Long,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val port: String,
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_sales_archive", indices = [Index(value = ["dateKey"], unique = true)])
data class DailySalesArchiveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val uniqueCardsCount: Int,
    val totalRevenueCents: Long,
    val totalDownloadBytes: Long,
    val totalUploadBytes: Long,
    val portBreakdownJson: String,
    val profileBreakdownJson: String,
    val savedAt: Long = System.currentTimeMillis()
)

/** Audit trail of every operation that changed the router or the archive. */
@Entity(tableName = "operation_log", indices = [Index("type"), Index("createdAt")])
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val summary: String,
    val detail: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "broadband_automation_config")
data class BroadbandAutomationConfigEntity(
    @PrimaryKey val id: Int = 1,
    val autoRenewEnabled: Boolean = false,
    val telegramBotTokenEnc: String = "",
    val telegramChatId: String = "",
    val paymentWebhookUrl: String = "",
    val smsNotificationRegex: String = "",
    val defaultPppService: String = "pppoe",
    val updatedAt: Long = System.currentTimeMillis()
)
