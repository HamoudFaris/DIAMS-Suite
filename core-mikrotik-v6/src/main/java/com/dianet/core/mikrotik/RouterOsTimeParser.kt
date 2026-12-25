package com.dianet.core.mikrotik

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Parsers for RouterOS value formats (durations, dates, byte sizes). Thread-safe. */
object RouterOsTimeParser {

    private val UNIT = Regex("(\\d+)(ms|w|d|h|m|s)")
    private val CLOCK_TAIL = Regex("(\\d+):(\\d{1,2})(?::(\\d{1,2}))?$")

    /** "1w2d3h4m5s", "1d02:03:04", "02:03:04", "90s" -> seconds. Empty / "never" / invalid -> 0. */
    fun parseDurationSeconds(raw: String?): Long {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s.equals("never", true) || s.equals("unlimited", true)) return 0L
        var total = 0L
        var prefix = s
        val m = CLOCK_TAIL.find(s)
        if (m != null) {
            val a = m.groupValues[1].toLong()
            val b = m.groupValues[2].toLong()
            val c = m.groupValues[3]
            total += if (c.isEmpty()) a * 60 + b else a * 3600 + b * 60 + c.toLong()
            prefix = s.substring(0, m.range.first)
        }
        for (u in UNIT.findAll(prefix)) {
            val n = u.groupValues[1].toLong()
            total += when (u.groupValues[2]) {
                "w" -> n * 604800L
                "d" -> n * 86400L
                "h" -> n * 3600L
                "m" -> n * 60L
                "s" -> n
                else -> 0L // ms
            }
        }
        return total
    }

    /** Seconds -> RouterOS duration text ("1d2h3m4s"). 0 -> "0s". */
    fun formatDuration(seconds: Long): String {
        var t = seconds.coerceAtLeast(0)
        if (t == 0L) return "0s"
        val sb = StringBuilder()
        val w = t / 604800; t %= 604800; if (w > 0) sb.append(w).append('w')
        val d = t / 86400; t %= 86400; if (d > 0) sb.append(d).append('d')
        val h = t / 3600; t %= 3600; if (h > 0) sb.append(h).append('h')
        val m = t / 60; t %= 60; if (m > 0) sb.append(m).append('m')
        if (t > 0) sb.append(t).append('s')
        return sb.toString()
    }

    private val PATTERNS = arrayOf("MMM/dd/yyyy HH:mm:ss", "MMM/dd/yyyy", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss")
    private val FORMATS = object : ThreadLocal<Array<SimpleDateFormat>>() {
        override fun initialValue(): Array<SimpleDateFormat> =
            Array(PATTERNS.size) { SimpleDateFormat(PATTERNS[it], Locale.ENGLISH).apply { isLenient = false } }
    }

    /** "dec/18/2026 08:41:36" (interpreted in [tz]) -> epoch millis, or null if not a date. */
    fun parseDateMillis(raw: String?, tz: TimeZone = TimeZone.getDefault()): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        for (f in FORMATS.get()!!) {
            f.timeZone = tz
            try { return f.parse(s)?.time } catch (_: Exception) {}
        }
        return null
    }

    /** "12345", "1.5G", "100M", "512k" -> bytes (RouterOS uses 1024-based suffixes). */
    fun parseBytes(raw: String?): Long {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return 0L
        s.toLongOrNull()?.let { return it }
        val m = Regex("^(\\d+(?:\\.\\d+)?)\\s*([kKmMgGtT])?[iI]?[bB]?$").find(s) ?: return 0L
        val n = m.groupValues[1].toDouble()
        val mult = when (m.groupValues[2].lowercase()) {
            "k" -> 1024.0
            "m" -> 1024.0 * 1024
            "g" -> 1024.0 * 1024 * 1024
            "t" -> 1024.0 * 1024 * 1024 * 1024
            else -> 1.0
        }
        return (n * mult).toLong()
    }

    /** "true"/"yes" -> true */
    fun parseBool(raw: String?): Boolean = raw?.trim()?.lowercase() in setOf("true", "yes", "on")
}
