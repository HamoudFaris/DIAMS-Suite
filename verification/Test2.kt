import com.dianet.core.mikrotik.*
import java.net.Socket

var fails = 0; var total = 0
fun ck(n: String, c: Boolean, x: String = "") { total++; if (c) println("PASS  $n") else { fails++; println("FAIL  $n  $x") } }
fun ctl(port: Int, line: String): String = Socket("127.0.0.1", port + 1000).use { s ->
    s.getOutputStream().write((line + "\n").toByteArray()); s.getOutputStream().flush(); s.getInputStream().bufferedReader().readLine() ?: "" }

class MemStore(n: Int, prefix: String, var override: String = "") : BatchStore {
    val cards = (1..n).map { CardRec(it.toLong(), "$prefix%03d".format(it), "pw$it", CardState.PENDING, override) }.toMutableList()
    val log = ArrayList<String>()
    override fun loadCards() = cards.toList()
    override fun mark(cardId: Long, status: String, error: String, routerId: String) {
        val i = cards.indexOfFirst { it.id == cardId }
        cards[i] = cards[i].copy(status = status)
        log.add("$cardId:$status")
    }
    fun count(s: String) = cards.count { it.status == s }
}


fun newProc(port: Int, store: BatchStore, uid: String, cancel: () -> Boolean = { false }, kind: String = "UM", profile: String = "200"): Pair<CardBatchProcessor, RouterOsClient> {
    val c = RouterOsClient("127.0.0.1", port, "admin", "secret"); c.connectAndLogin()
    return CardBatchProcessor(UmApi(c), RouterExtrasApi(c), BatchSpec(uid, kind, profile, "admin", 1, false), store, cancel, { _, _, _, _, _ -> }, 0L) to c
}
fun usersJson(port: Int): String = ctl(port, "users")
fun occurrences(hay: String, needle: String) = hay.split(needle).size - 1

fun main(args: Array<String>) {
    val port = args[0].toInt()

    // 1) normal batch
    val s1 = MemStore(20, "A")
    var (p, c) = newProc(port, s1, "uid-1")
    var r = p.run()
    ck("normal: 20 added", r.added == 20 && s1.count(CardState.ADDED) == 20 && !r.stopped, "$r")
    ck("normal: each user created once", ctl(port, "count /tool/user-manager/user/add").toInt() == 20)
    ck("normal: each activated once", ctl(port, "count /tool/user-manager/user/create-and-activate-profile").toInt() == 20)

    // 2) connection dropped AFTER the router executed the user add
    val s2 = MemStore(10, "B")
    ctl(port, "fault drop_after_exec:/tool/user-manager/user/add")
    var (p2, c2) = newProc(port, s2, "uid-2")
    r = p2.run()
    ck("drop after add: all 10 added, no duplicates", r.added == 10 && s2.count(CardState.ADDED) == 10, "$r")
    ck("drop after add: exactly 10 add commands for batch B (no resend)", ctl(port, "count /tool/user-manager/user/add").toInt() == 30, ctl(port, "count /tool/user-manager/user/add"))
    ck("drop after add: B-users exist once", (1..10).all { occurrences(usersJson(port), "\"username\": \"B%03d\"".format(it)) == 1 })

    // 3) connection dropped BEFORE the router executed the add
    val s3 = MemStore(5, "C")
    ctl(port, "fault drop_before_exec")
    var (p3, c3) = newProc(port, s3, "uid-3")
    r = p3.run()
    ck("drop before add: all added, each exactly once", r.added == 5 && (1..5).all { occurrences(usersJson(port), "\"username\": \"C%03d\"".format(it)) == 1 }, "$r")

    // 4) connection dropped AFTER activation was executed -> must NOT activate again
    val s4 = MemStore(4, "D")
    ctl(port, "fault drop_after_exec:/tool/user-manager/user/create-and-activate-profile")
    var (p4, c4) = newProc(port, s4, "uid-4")
    r = p4.run()
    val usersNow = usersJson(port)
    ck("drop after activation: batch completes", r.added == 4 && s4.count(CardState.ADDED) == 4, "$r ${s4.log}")
    ck("drop after activation: no card activated twice", occurrences(usersNow, "\"acts\": 2") == 0 && occurrences(usersNow, "\"acts\": 1") >= 4)

    // 5) conflict with a foreign user
    val s5 = MemStore(5, "E")
    val rc = RouterOsClient("127.0.0.1", port, "admin", "secret"); rc.connectAndLogin()
    UmApi(rc).addUser("admin", "E003", "other", 1, false, "manually-created")
    var (p5, c5) = newProc(port, s5, "uid-5")
    r = p5.run()
    ck("conflict: foreign user not touched, card FAILED, others continue", s5.cards[2].status == CardState.FAILED && s5.count(CardState.ADDED) == 4 && r.failed == 1, "$r")
    ck("conflict: foreign user kept its password", usersJson(port).contains("\"password\": \"other\""))

    // 6) resume: USER_ADDED / ACTIVATING / UNVERIFIED states
    val s6 = MemStore(4, "F")
    val api = UmApi(rc)
    for (i in 1..3) api.addUser("admin", "F00$i", "pw$i", 1, false, "DIAMS:uid-6")
    api.activateProfile("admin", "F002", "200")        // router: F002 active
    s6.cards[0] = s6.cards[0].copy(status = CardState.USER_ADDED)     // created, activation not started
    s6.cards[1] = s6.cards[1].copy(status = CardState.ACTIVATING)     // activation was in flight and DID happen
    s6.cards[2] = s6.cards[2].copy(status = CardState.ACTIVATING)     // activation in flight, did NOT happen (F003 blank)
    val before = ctl(port, "count /tool/user-manager/user/create-and-activate-profile").toInt()
    var (p6, c6) = newProc(port, s6, "uid-6")
    r = p6.run()
    val after = ctl(port, "count /tool/user-manager/user/create-and-activate-profile").toInt()
    ck("resume: USER_ADDED activated", s6.cards[0].status == CardState.ADDED)
    ck("resume: ACTIVATING+router active -> ADDED without re-activation", s6.cards[1].status == CardState.ADDED)
    ck("resume: ACTIVATING+router blank -> UNVERIFIED (human decides, no auto activation)", s6.cards[2].status == CardState.UNVERIFIED)
    ck("resume: PENDING card created+activated", s6.cards[3].status == CardState.ADDED)
    ck("resume: only 2 activations sent (F001 and F004)", after - before == 2, "${after - before}")

    // 7) cancel in the middle, then resume
    val s7 = MemStore(12, "G")
    var cnt = 0
    var (p7, c7) = newProc(port, s7, "uid-7", { cnt++ >= 5 })
    r = p7.run()
    ck("cancel: stopped with 5 added", r.stopped && r.added == 5 && s7.count(CardState.PENDING) == 7, "$r")
    var (p7b, c7b) = newProc(port, s7, "uid-7")
    r = p7b.run()
    ck("resume after cancel: all 12 added, no duplicates", s7.count(CardState.ADDED) == 12 && (1..12).all { occurrences(usersJson(port), "\"username\": \"G%03d\"".format(it)) == 1 }, "$r")

    // 8) router refuses activation (profile does not exist) -> stop, nothing else is touched
    val s8 = MemStore(6, "H", override = "")
    var (p8, c8) = newProc(port, s8, "uid-8", profile = "BAD")
    r = p8.run()
    ck("bad profile: batch stops at first card", r.stopped && s8.count(CardState.ADDED) == 0 && s8.cards[0].status == CardState.USER_ADDED && s8.count(CardState.PENDING) == 5, "$r ${s8.cards.map { it.status }}")

    // 9) hotspot flow incl. drop after exec
    val s9 = MemStore(6, "S", override = "")
    ctl(port, "fault drop_after_exec:/ip/hotspot/user/add")
    var (p9, c9) = newProc(port, s9, "uid-9", kind = "HOTSPOT", profile = "default")
    r = p9.run()
    ck("hotspot: 6 added", r.added == 6 && s9.count(CardState.ADDED) == 6, "$r")
    ck("hotspot: exactly 6 add commands", ctl(port, "count /ip/hotspot/user/add").toInt() == 6, ctl(port, "count /ip/hotspot/user/add"))

    println("\n$total checks, $fails failures")
    if (fails > 0) kotlin.system.exitProcess(1)
}
