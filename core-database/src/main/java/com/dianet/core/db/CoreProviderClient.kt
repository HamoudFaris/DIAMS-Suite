package com.dianet.core.db

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper

/**
 * For the management / accounting apps: reads DiaUMS MOBILE's database through its ContentProvider.
 * These apps NEVER create or open the database themselves.
 */
class CoreProviderClient(private val context: Context) {

    fun isAvailable(): Boolean {
        val c = try {
            context.contentResolver.acquireContentProviderClient(DiaCoreContract.uri(DiaCoreContract.T_BATCHES))
        } catch (e: Exception) { null }
        return if (c != null) { c.release(); true } else false
    }

    fun query(
        table: String, selection: String? = null, args: Array<String>? = null, order: String? = null
    ): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        val cur = context.contentResolver.query(DiaCoreContract.uri(table), null, selection, args, order) ?: return out
        cur.use { c ->
            val names = c.columnNames
            while (c.moveToNext()) {
                val row = LinkedHashMap<String, Any?>()
                for (i in names.indices) {
                    row[names[i]] = when (c.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                        Cursor.FIELD_TYPE_STRING -> c.getString(i)
                        else -> null
                    }
                }
                out.add(row)
            }
        }
        return out
    }

    fun count(table: String, selection: String? = null, args: Array<String>? = null): Int = query(table, selection, args).size

    /** Accounting decision on a batch (APPROVED / REJECTED ...). */
    fun setBatchAccounting(batchId: Long, status: String, note: String = ""): Int {
        val v = ContentValues().apply { put("accountingStatus", status); put("accountingNote", note) }
        return context.contentResolver.update(DiaCoreContract.uri(DiaCoreContract.T_BATCHES), v, "id = ?", arrayOf(batchId.toString()))
    }

    fun setBatchDistributor(batchId: Long, name: String): Int {
        val v = ContentValues().apply { put("distributorName", name) }
        return context.contentResolver.update(DiaCoreContract.uri(DiaCoreContract.T_BATCHES), v, "id = ?", arrayOf(batchId.toString()))
    }

    /** Decide if an archived card counts as SOLD / RETURNED / LOSS. [table] = T_EXPIRED or T_DELETED. */
    fun setDisposition(table: String, id: Long, disposition: String, note: String = ""): Int {
        val v = ContentValues().apply { put("disposition", disposition); put("dispositionNote", note) }
        return context.contentResolver.update(DiaCoreContract.uri(table), v, "id = ?", arrayOf(id.toString()))
    }

    /** Calls [onChange] (main thread) whenever [table] changes in DiaUMS MOBILE. Call unregister() to stop. */
    fun observe(table: String, onChange: () -> Unit): () -> Unit {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { onChange() }
        }
        context.contentResolver.registerContentObserver(DiaCoreContract.uri(table), false, obs)
        return { context.contentResolver.unregisterContentObserver(obs) }
    }
}
