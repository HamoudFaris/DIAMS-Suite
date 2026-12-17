package com.dianet.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "router_login_history")
data class RouterLoginHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val host: String,
    val apiPort: Int = 8728,
    val username: String,
    val password: String,
    val loadUserManagerDefault: Boolean = true,
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "points_of_sale")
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
    val fontSizeSp: Float = 12.0f,
    val textColorHex: String = "#0F172A",
    val userOffsetXPercent: Float = 12f,
    val userOffsetYPercent: Float = 45f,
    val passOffsetXPercent: Float = 12f,
    val passOffsetYPercent: Float = 62f,
    val posOffsetXPercent: Float = 8f,
    val posOffsetYPercent: Float = 82f,
    val qrOffsetXPercent: Float = 75f,
    val qrOffsetYPercent: Float = 65f,
    val showPassword: Boolean = false,
    val showQrCode: Boolean = true,
    val showPosName: Boolean = true,
    val qrBaseUrl: String = "http://d.net/login?username=",
    val backgroundImageUri: String? = null
)

@Entity(tableName = "voucher_batches")
data class VoucherBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileName: String,
    val profilePrice: Double,
    val cardCount: Int,
    val prefix: String,
    val posName: String?,
    val pdfFileName: String,
    val pdfLocalPath: String?,
    val accountingStatus: String = "PENDING_APPROVAL",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "printed_vouchers")
data class PrintedVoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val username: String,
    val password: String,
    val profileName: String,
    val posName: String?,
    val sharedUsers: Int = 1,
    val bindMacOnFirstUse: Boolean = false,
    val addedToMikroTik: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "deleted_vouchers_archive")
data class DeletedVoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val password: String,
    val profileName: String,
    val profilePrice: Double,
    val posName: String?,
    val deleteReason: String,
    val restoredToRouter: Boolean = false,
    val deletedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_sales_archive")
data class DailySalesArchiveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val uniqueCardsCount: Int,
    val totalRevenue: Double,
    val totalDownloadBytes: Long,
    val totalUploadBytes: Long,
    val portBreakdownJson: String,
    val profileBreakdownJson: String,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "broadband_automation_config")
data class BroadbandAutomationConfigEntity(
    @PrimaryKey val id: Int = 1,
    val autoRenewEnabled: Boolean = false,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val paymentWebhookUrl: String = "",
    val smsNotificationRegex: String = "",
    val defaultPppService: String = "ppp",
    val updatedAt: Long = System.currentTimeMillis()
)