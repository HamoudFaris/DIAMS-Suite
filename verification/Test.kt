import com.dianet.core.mikrotik.*
import java.net.Socket
import java.util.TimeZone

var failures = 0
var checks = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    checks++
    if (cond) println("PASS  $name") else { failures++; println("FAIL  $name  $extra") }
}
fun ctl(port: Int, line: String): String {
    Socket("127.0.0.1", port + 1000).use { s ->
        s.getOutputStream().write((line + "\n").toByteArray()); s.getOutputStream().flush()
        return s.getInputStream().bufferedReader().readLine() ?: ""
    }
}
inline fun <reified T : Throwable> throwsA(block: () -> Unit): T? = try { block(); null } catch (e: Throwable) { if (e is T) e else throw e }

fun main(args: Array<String>) {
    val port = args[0].toInt()
    val legacyPort = args[1].toInt()

    // ---- parsers
    val P = RouterOsTimeParser
    check("duration 1w2d3h4m5s", P.parseDurationSeconds("1w2d3h4m5s") == 604800L + 2*86400 + 3*3600 + 4*60 + 5)
    check("duration 1d02:03:04", P.parseDurationSeconds("1d02:03:04") == 86400L + 2*3600 + 3*60 + 4, "${P.parseDurationSeconds("1d02:03:04")}")
    check("duration 3w1d12:00:00", P.parseDurationSeconds("3w1d12:00:00") == 3*604800L + 86400 + 12*3600)
    check("duration 02:03:04", P.parseDurationSeconds("02:03:04") == 7384L)
    check("duration 0s/blank/never", P.parseDurationSeconds("0s") == 0L && P.parseDurationSeconds("") == 0L && P.parseDurationSeconds("never") == 0L)
    check("duration 30d", P.parseDurationSeconds("30d") == 30*86400L)
    check("format 90061", P.formatDuration(90061) == "1d1h1m1s", P.formatDuration(90061))
    check("format roundtrip", P.parseDurationSeconds(P.formatDuration(1234567)) == 1234567L)
    val utc = TimeZone.getTimeZone("UTC")
    check("date lowercase month", P.parseDateMillis("dec/18/2026 08:41:36", utc) == 1797583296000L, "${P.parseDateMillis("dec/18/2026 08:41:36", utc)}")
    check("date jan/02/1970", P.parseDateMillis("jan/02/1970 00:53:48", utc) == 86400000L + 3228000L)
    check("date garbage -> null", P.parseDateMillis("hello", utc) == null && P.parseDateMillis("", utc) == null && P.parseDateMillis("dec/18/", utc) == null)
    check("date iso", P.parseDateMillis("2026-12-18 08:41:36", utc) == 1797583296000L)
    check("bytes plain/suffix", P.parseBytes("12345") == 12345L && P.parseBytes("1G") == 1073741824L && P.parseBytes("1.5M") == 1572864L && P.parseBytes("512k") == 524288L && P.parseBytes("0B") == 0L)

    // ---- length encoding
    for ((n, expectedBytes) in listOf(0 to 1, 1 to 1, 127 to 1, 128 to 2, 16383 to 2, 16384 to 3, 2097151 to 3, 2097152 to 4, 268435455 to 4)) {
        check("encodeLength($n) size=$expectedBytes", RouterOsClient.encodeLength(n).size == expectedBytes)
    }

    // ---- login + framing with big words
    val c = RouterOsClient("127.0.0.1", port, "admin", "secret")
    c.connectAndLogin()
    check("connected", c.isConnected)
    for (len in listOf(10, 127, 128, 200, 16383, 16384, 20000, 70000, 2200000)) {
        val data = "x".repeat(len)
        val r = c.read(listOf("/test/len", "=data=$data"))
        check("framing len=$len", r.rows.firstOrNull()?.get("len") == len.toString(), r.rows.toString().take(80))
    }
    val bad = RouterOsClient("127.0.0.1", port, "admin", "wrong")
    val t = throwsA<RouterOsTrapException> { bad.connectAndLogin() }
    check("wrong password -> trap", t != null && t.trapMessage.contains("invalid user name"), t?.message ?: "none")
    val leg = RouterOsClient("127.0.0.1", legacyPort, "admin", "secret")
    leg.connectAndLogin()
    check("legacy md5 login", leg.isConnected)

    val api = UmApi(c)
    val res = api.resource()
    check("resource parsed", res.version.startsWith("6.49") && res.freeHddBytes == 35778560L && res.totalHddBytes == 134217728L)

    // ---- add flow
    val id1 = api.addUser("admin", "u0001", "p0001", 1, true, "DIAMS:b1")
    check("addUser returns id", id1 == "*1", "$id1")
    val dup = throwsA<RouterOsTrapException> { api.addUser("admin", "u0001", "px", 1, false, "") }
    check("duplicate -> trap (no overwrite)", dup != null && dup.trapMessage.contains("already have"))
    api.activateProfile("admin", "u0001", "200")
    val u = api.findUser("u0001")
    check("findUser + fields", u != null && u.actualProfile == "200" && u.comment == "DIAMS:b1" && u.uptimeUsedSec == 86400L + 7384 && u.downloadUsed == 1000L, "$u")
    check("findUser missing -> null", api.findUser("nope") == null)
    check("bind flag sent", ctl(port, "users").contains("\"bind\": \"yes\""))
    check("existingUsernames lowercase", api.existingUsernames().contains("u0001"))

    // ---- ambiguous write: server executes then drops the connection
    ctl(port, "fault drop_after_exec:/tool/user-manager/user/add")
    val amb = throwsA<RouterOsAmbiguousWriteException> { api.addUser("admin", "u0002", "p0002", 1, false, "DIAMS:b1") }
    check("drop after exec -> Ambiguous exception", amb != null)
    check("command NOT re-sent automatically (count of adds for u0002 == 1)", ctl(port, "users").split("\"username\": \"u0002\"").size - 1 == 1)
    val verify = api.findUser("u0002")   // client must auto-reconnect for the verification read
    check("verification read finds the user after reconnect", verify != null && verify.comment == "DIAMS:b1")
    val addCount = ctl(port, "count /tool/user-manager/user/add").toInt()
    check("router saw exactly 3 add attempts (u0001, dup u0001, u0002)", addCount == 3, "$addCount")

    // ---- drop BEFORE executing a write -> ambiguous too (we cannot know), never resent
    ctl(port, "fault drop_before_exec")
    val amb2 = throwsA<RouterOsAmbiguousWriteException> { api.addUser("admin", "u0003", "p0003", 1, false, "DIAMS:b1") }
    check("drop before exec -> Ambiguous", amb2 != null)
    check("u0003 does not exist (so a safe retry after verification is possible)", api.findUser("u0003") == null)
    api.addUser("admin", "u0003", "p0003", 1, false, "DIAMS:b1")
    check("manual retry after verification creates it once", ctl(port, "users").split("\"username\": \"u0003\"").size - 1 == 1)

    // ---- read retry after dropped connection (idempotent)
    ctl(port, "fault drop_before_exec")
    val r2 = api.findUser("u0001")
    check("read auto-retries once after drop", r2 != null)

    // ---- mid-stream drop does not duplicate rows and raises connection exception
    ctl(port, "fault drop_mid_stream")
    val ex = throwsA<RouterOsConnectionException> { api.users() }
    check("mid-stream drop -> connection exception (no silent partial list)", ex != null)
    check("after mid-stream drop the client recovers", api.users().size >= 3)

    // ---- activation with trap does not leave connection broken
    val trap = throwsA<RouterOsTrapException> { api.activateProfile("admin", "ghost", "200") }
    check("activate unknown user -> trap", trap != null)
    check("connection still usable after trap", api.findUser("u0001") != null)

    // ---- remove
    api.removeUser(api.findUser("u0003")!!.id)
    check("removed", api.findUser("u0003") == null)
    val rt = throwsA<RouterOsTrapException> { api.removeUser("*FFFF") }
    check("remove missing id -> trap", rt != null)

    // ---- sessions aggregation + clock offset
    ctl(port, "clock 11:41:36")  // router shows +3h compared with phone (UTC in this test)
    val now = System.currentTimeMillis()
    val off = api.clockOffsetMillis(utc, 1797583296000L)   // phone says 08:41:36 UTC
    check("clock offset = +3h", off == 3 * 3600 * 1000L, "$off")
    ctl(port, "clock 08:41:36")
    val sess = """[
      {"user":"u0001","from-time":"dec/18/2026 10:00:00","till-time":"dec/18/2026 11:00:00","uptime":"1h","download":"1000","upload":"200","nas-port-id":"ether2"},
      {"user":"u0001","from-time":"dec/17/2026 10:00:00","till-time":"dec/17/2026 10:30:00","uptime":"30m","download":"500","upload":"100","nas-port-id":"ether3"},
      {"user":"u0002","from-time":"dec/18/2026 09:00:00","till-time":"","uptime":"0s","download":"0","upload":"0"},
      {"user":"u0004","from-time":"dec/18/2026 12:00:00","uptime":"5m","download":"10","upload":"5","active":"true"}
    ]"""
    ctl(port, "sessions " + sess.replace("\n", " "))
    val agg = api.aggregateSessions(0L, utc)
    check("never-used session ignored (u0002)", !agg.containsKey("u0002"))
    check("u0001 aggregated 2 sessions", agg["u0001"]?.sessionCount == 2 && agg["u0001"]?.downloadBytes == 1500L && agg["u0001"]?.uploadBytes == 300L)
    check("first use = earliest from-time", agg["u0001"]?.firstFromMillis == P.parseDateMillis("dec/17/2026 10:00:00", utc))
    check("port of first session", agg["u0001"]?.port == "ether3")
    check("active session counted", agg["u0004"]?.active == true)
    val agg2 = api.aggregateSessions(3 * 3600 * 1000L, utc)
    check("offset applied", agg2["u0001"]!!.firstFromMillis == agg["u0001"]!!.firstFromMillis - 3 * 3600 * 1000L)

    // ---- cancellation inside stream closes socket, next call reconnects
    val cx = throwsA<RouterOsException> { api.aggregateSessions(0L, utc, { true }) }
    check("cancel aborts stream", cx != null)
    check("client usable after cancel", api.findUser("u0001") != null)

    println("\n$checks checks, $failures failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
