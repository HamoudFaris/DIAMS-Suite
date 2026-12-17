package com.dianet.core.db

import android.content.*
import android.database.Cursor
import android.net.Uri

class DiaCoreContentProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.dianet.networkprint.coreprovider"
        val URI_BATCHES: Uri = Uri.parse("content://$AUTHORITY/voucher_batches")
        val URI_DELETED: Uri = Uri.parse("content://$AUTHORITY/deleted_vouchers")
        val URI_SALES: Uri = Uri.parse("content://$AUTHORITY/daily_sales")

        private const val CODE_BATCHES = 1
        private const val CODE_DELETED = 2
        private const val CODE_SALES = 3

        private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "voucher_batches", CODE_BATCHES)
            addURI(AUTHORITY, "deleted_vouchers", CODE_DELETED)
            addURI(AUTHORITY, "daily_sales", CODE_SALES)
        }
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val db = DiaCoreDatabase.getInstance(ctx)
        return when (matcher.match(uri)) {
            CODE_BATCHES -> db.batchAndVoucherDao().cursorAllBatches()
            CODE_DELETED -> db.batchAndVoucherDao().cursorAllDeleted()
            CODE_SALES -> db.salesArchiveDao().cursorAllSales()
            else -> null
        }?.apply { setNotificationUri(ctx.contentResolver, uri) }
    }

    override fun getType(uri: Uri): String? = "vnd.android.cursor.dir/vnd.$AUTHORITY"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}