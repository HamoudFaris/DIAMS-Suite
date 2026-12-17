package com.dianet.core.mikrotik

import java.text.SimpleDateFormat
import java.util.Locale

object RouterOsTimeParser {
    private val rosDateFormat = SimpleDateFormat("MMM/dd/yyyy HH:mm:ss", Locale.US)

    fun parseRosDateMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return try { rosDateFormat.parse(raw.trim())?.time } catch (_: Exception) { null }
    }

    fun parseDurationSeconds(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val s = raw.trim().lowercase(Locale.US)
        if (s.contains(":")) {
            val parts = s.split(":").mapNotNull { it.toLongOrNull() }
            if (parts.size == 3) return parts[0] * 3600 + parts[1] * 60 + parts[2]
        }
        var total = 0L
        val regex = Regex("(\\d+)([wdhms])")
        regex.findAll(s).forEach { m ->
            val v = m.groupValues[1].toLongOrNull() ?: 0L
            total += when (m.groupValues[2]) {
                "w" -> v * 604800L
                "d" -> v * 86400L
                "h" -> v * 3600L
                "m" -> v * 60L
                "s" -> v
                else -> 0L
            }
        }
        return total
    }

    fun parseBytes(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val s = raw.trim().uppercase(Locale.US)
        val num = s.takeWhile { it.isDigit() || it == '.' }.toDoubleOrNull() ?: return 0L
        return when {
            s.endsWith("G") || s.endsWith("GB") -> (num * 1024 * 1024 * 1024).toLong()
            s.endsWith("M") || s.endsWith("MB") -> (num * 1024 * 1024).toLong()
            s.endsWith("K") || s.endsWith("KB") -> (num * 1024).toLong()
            else -> num.toLong()
        }
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(Locale.US, "%.2f GB", mb / 1024.0)
        else String.format(Locale.US, "%.1f MB", mb)
    }
}