package com.dianet.networkprint.runtime

import java.security.SecureRandom

enum class CodeCharset(val label: String) {
    DIGITS("أرقام"), LETTERS("حروف"), MIXED("أرقام وحروف");

    val pool: String
        get() = when (this) {
            DIGITS -> "0123456789"
            LETTERS -> "abcdefghjkmnpqrstuvwxyz"          // no i, l, o (confusable)
            MIXED -> "23456789abcdefghjkmnpqrstuvwxyz"    // no 0, 1, i, l, o
        }

    companion object {
        fun fromLabel(l: String): CodeCharset = values().firstOrNull { it.label == l } ?: DIGITS
    }
}

class GenerationResult(val cards: List<Pair<String, String>>, val shortfall: Int)

/** Pure logic (no Android): generates codes that are not in [taken] (router + local archive, lower-case). */
object CardGenerator {
    fun generate(
        count: Int, userLen: Int, passLen: Int, prefix: String, charset: CodeCharset,
        matchUserAndPass: Boolean, taken: Set<String>, rnd: SecureRandom = SecureRandom()
    ): GenerationResult {
        val pool = charset.pool
        val bodyLen = (userLen - prefix.length).coerceAtLeast(3)
        val used = HashSet<String>(taken)
        val out = ArrayList<Pair<String, String>>(count)
        var attempts = 0
        val maxAttempts = count.toLong() * 200L + 1000L
        fun token(len: Int): String {
            val sb = StringBuilder(len)
            repeat(len) { sb.append(pool[rnd.nextInt(pool.length)]) }
            return sb.toString()
        }
        while (out.size < count && attempts < maxAttempts) {
            attempts++
            val u = prefix + token(bodyLen)
            val key = u.lowercase()
            if (key in used) continue
            used.add(key)
            val p = if (matchUserAndPass) u else token(passLen.coerceAtLeast(3))
            out.add(u to p)
        }
        return GenerationResult(out, count - out.size)
    }
}
