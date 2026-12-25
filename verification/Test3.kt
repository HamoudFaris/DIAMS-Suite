import com.dianet.networkprint.runtime.*
fun main() {
    var f = 0
    fun ck(n: String, c: Boolean) { if (c) println("PASS  $n") else { f++; println("FAIL  $n") } }
    val taken = HashSet<String>(); for (i in 0..899) taken.add("%03d".format(100 + i))   // all 3-digit numbers except <100 taken
    val r = CardGenerator.generate(500, 8, 8, "", CodeCharset.DIGITS, true, setOf("12345678", "00000001"))
    ck("500 unique 8-digit codes", r.cards.size == 500 && r.cards.map { it.first }.toSet().size == 500 && r.shortfall == 0)
    ck("avoids taken codes", r.cards.none { it.first == "12345678" || it.first == "00000001" })
    ck("match user==pass", r.cards.all { it.first == it.second })
    val r2 = CardGenerator.generate(50, 8, 6, "ab", CodeCharset.MIXED, false, emptySet())
    ck("prefix kept, length 8", r2.cards.all { it.first.startsWith("ab") && it.first.length == 8 })
    ck("password length 6, no confusable chars", r2.cards.all { it.second.length == 6 && it.second.none { c -> c in "01ilo" } })
    val r3 = CardGenerator.generate(50, 3, 3, "", CodeCharset.DIGITS, true, (0..999).map { "%03d".format(it) }.filter { it.toInt() >= 20 }.toSet())
    ck("shortfall reported when code space is exhausted", r3.cards.size == 20 && r3.shortfall == 30)
    ck("case-insensitive uniqueness", CardGenerator.generate(100, 4, 4, "", CodeCharset.LETTERS, true, emptySet()).cards.map { it.first.lowercase() }.toSet().size == 100)
    if (f > 0) kotlin.system.exitProcess(1)
}
