package com.dianet.core.db

import android.net.Uri

/**
 * PUBLIC CONTRACT between DiaUMS MOBILE (owner of the database) and the other DIAMS apps.
 * Other apps must only use these constants + CoreProviderClient. They never open the database themselves.
 */
object DiaCoreContract {
    const val AUTHORITY = "com.dianet.networkprint.coreprovider"
    const val PERMISSION = "com.dianet.diams.permission.CORE_DB"
    const val OWNER_PACKAGE = "com.dianet.networkprint"

    // readable tables (exposed through the ContentProvider)
    const val T_BATCHES = "card_batches"
    const val T_CARDS = "batch_cards"
    const val T_PRINT_JOBS = "print_jobs"
    const val T_EXPIRED = "expired_cards_archive"
    const val T_DELETED = "deleted_cards_archive"
    const val T_SALES = "card_sales"
    const val T_DAILY = "daily_sales_archive"
    const val T_LOG = "operation_log"
    const val T_POS = "points_of_sale"

    val READABLE_TABLES = setOf(T_BATCHES, T_CARDS, T_PRINT_JOBS, T_EXPIRED, T_DELETED, T_SALES, T_DAILY, T_LOG, T_POS)

    /** The ONLY columns other apps may change (accounting decisions). */
    val WRITABLE_COLUMNS: Map<String, Set<String>> = mapOf(
        T_BATCHES to setOf("accountingStatus", "accountingNote", "distributorName"),
        T_EXPIRED to setOf("disposition", "dispositionNote"),
        T_DELETED to setOf("disposition", "dispositionNote")
    )

    fun uri(table: String): Uri = Uri.parse("content://$AUTHORITY/$table")

    // card_batches.status
    const val BATCH_GENERATED = "GENERATED"
    const val BATCH_ADDING = "ADDING"
    const val BATCH_INCOMPLETE = "INCOMPLETE"
    const val BATCH_COMPLETE = "COMPLETE"
    const val BATCH_CANCELLED = "CANCELLED"

    // card_batches.accountingStatus
    const val ACC_PENDING = "PENDING_APPROVAL"
    const val ACC_APPROVED = "APPROVED"
    const val ACC_REJECTED = "REJECTED"

    // batch_cards.status
    const val CARD_PENDING = "PENDING"
    const val CARD_USER_ADDED = "USER_ADDED"
    const val CARD_ACTIVATING = "ACTIVATING"
    const val CARD_ADDED = "ADDED"
    const val CARD_FAILED = "FAILED"
    const val CARD_UNVERIFIED = "UNVERIFIED"

    // archives: removalStatus
    const val REMOVAL_PENDING = "PENDING"
    const val REMOVAL_DONE = "REMOVED"
    const val REMOVAL_SKIPPED = "SKIPPED"

    // archives: disposition (decided from the management / accounting apps)
    const val DISP_UNDECIDED = "UNDECIDED"
    const val DISP_SOLD = "SOLD"
    const val DISP_RETURNED = "RETURNED"
    const val DISP_LOSS = "LOSS"

    // expired category
    const val EXP_VALIDITY = "VALIDITY"
    const val EXP_DATA = "DATA"
    const val EXP_TIME = "TIME"

    // batch kind
    const val KIND_UM = "UM"
    const val KIND_RESTORE = "RESTORE"
    const val KIND_HOTSPOT = "HOTSPOT"
    const val KIND_BROADBAND = "BROADBAND"
}
