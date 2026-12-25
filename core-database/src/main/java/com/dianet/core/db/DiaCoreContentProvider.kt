package com.dianet.core.db

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteQueryBuilder

/**
 * Read access to the archive tables for the other DIAMS apps (management / accounting) + a very small,
 * whitelisted write access (accounting decisions only). Declared in DiaUMS MOBILE's manifest, protected by
 * the signature permission [DiaCoreContract.PERMISSION] (only apps signed with the same key can use it).
 *
 * URI: content://com.dianet.networkprint.coreprovider/<table>
 */
class DiaCoreContentProvider : ContentProvider() {

    private val colRegex = Regex("^[A-Za-z0-9_*]+$")
    private val orderRegex = Regex("^[A-Za-z0-9_, ]+$")

    override fun onCreate(): Boolean = true

    private fun table(uri: Uri): String {
        val t = uri.lastPathSegment ?: throw IllegalArgumentException("missing table")
        require(t in DiaCoreContract.READABLE_TABLES) { "table not exposed: $t" }
        return t
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor {
        val ctx = context ?: throw IllegalStateException("no context")
        val t = table(uri)
        val builder = SupportSQLiteQueryBuilder.builder(t)
        if (projection != null) {
            require(projection.all { colRegex.matches(it) }) { "bad projection" }
            builder.columns(projection.map { it }.toTypedArray())
        }
        if (selection != null) builder.selection(selection, selectionArgs?.map { it as Any? }?.toTypedArray())
        if (sortOrder != null && orderRegex.matches(sortOrder)) builder.orderBy(sortOrder)
        val cursor = DiaCoreDatabase.getInstance(ctx).openHelper.readableDatabase.query(builder.create())
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        val ctx = context ?: return 0
        val t = table(uri)
        val allowed = DiaCoreContract.WRITABLE_COLUMNS[t] ?: return 0
        if (values == null || selection.isNullOrBlank()) return 0   // an update must always be targeted
        val cv = ContentValues()
        for ((k, v) in values.valueSet()) {
            if (k in allowed) cv.put(k, v?.toString())
        }
        if (cv.size() == 0) return 0
        if (t == DiaCoreContract.T_BATCHES) cv.put("updatedAt", System.currentTimeMillis())
        val n = DiaCoreDatabase.getInstance(ctx).openHelper.writableDatabase
            .update(t, SQLiteDatabase.CONFLICT_NONE, cv, selection, selectionArgs?.map { it as Any? }?.toTypedArray())
        if (n > 0) ctx.contentResolver.notifyChange(DiaCoreContract.uri(t), null)
        return n
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.${DiaCoreContract.AUTHORITY}.${table(uri)}"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("read-only provider")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("read-only provider")
}
