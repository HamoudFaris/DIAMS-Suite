package com.dianet.core.mikrotik

import java.util.TimeZone

/**
 * User Manager v5 (RouterOS 6.x) operations. All functions are BLOCKING: call them from a background thread.
 * Write operations are never repeated automatically (see RouterOsClient.write).
 */
class UmApi(val client: RouterOsClient) {

    private val UM = "/tool/user-manager"

    // ------------------------------------------------------------------ system

    fun resource(): RouterResource {
        val r = client.read(listOf("/system/resource/print")).rows.firstOrNull() ?: emptyMap()
        val id = client.read(listOf("/system/identity/print")).rows.firstOrNull()?.get("name") ?: "MikroTik"
        return RouterResource(
            identity = id,
            version = r["version"] ?: "?",
            boardName = r["board-name"] ?: "",
            uptime = r["uptime"] ?: "",
            cpuLoad = r["cpu-load"]?.toIntOrNull() ?: 0,
            freeMemoryBytes = r["free-memory"]?.toLongOrNull() ?: 0L,
            totalMemoryBytes = r["total-memory"]?.toLongOrNull() ?: 0L,
            freeHddBytes = r["free-hdd-space"]?.toLongOrNull() ?: 0L,
            totalHddBytes = r["total-hdd-space"]?.toLongOrNull() ?: 0L
        )
    }

    /**
     * Difference between the router clock and the phone clock, rounded to 15 minutes
     * (so that only a real time-zone difference is corrected, not small drift).
     * Router timestamps must be converted with: epoch = parse(raw, deviceTz) - offset.
     */
    fun clockOffsetMillis(deviceTz: TimeZone = TimeZone.getDefault(), nowMillis: Long = System.currentTimeMillis()): Long {
        val row = client.read(listOf("/system/clock/print")).rows.firstOrNull() ?: return 0L
        val raw = "${row["date"].orEmpty()} ${row["time"].orEmpty()}".trim()
        val routerAsDevice = RouterOsTimeParser.parseDateMillis(raw, deviceTz) ?: return 0L
        val diff = routerAsDevice - nowMillis
        val q = 15 * 60 * 1000.0
        return (Math.round(diff / q) * q).toLong()
    }

    fun defaultCustomer(): String {
        val rows = client.read(listOf("$UM/customer/print", "=.proplist=login")).rows
        return rows.firstOrNull()?.get("login")?.takeIf { it.isNotBlank() } ?: "admin"
    }

    fun userManagerPresent(): Boolean = try {
        client.read(listOf("$UM/customer/print", "=.proplist=login"))
        true
    } catch (e: RouterOsTrapException) { false }

    // ------------------------------------------------------------------ profiles

    fun profiles(): List<UmProfile> {
        val profs = client.read(listOf("$UM/profile/print", "=.proplist=.id,name,name-for-users,price,validity,starts-at")).rows
        val limits = client.read(
            listOf("$UM/profile/limitation/print", "=.proplist=.id,name,download-limit,upload-limit,transfer-limit,uptime-limit")
        ).rows.associateBy { it["name"].orEmpty() }
        val links = HashMap<String, String>()
        client.read(listOf("$UM/profile/profile-limitation/print", "=.proplist=profile,limitation")).rows.forEach {
            val p = it["profile"].orEmpty(); if (p.isNotEmpty() && !links.containsKey(p)) links[p] = it["limitation"].orEmpty()
        }
        return profs.map { p ->
            val name = p["name"].orEmpty()
            val limName = links[name]
            val lim = limName?.let { limits[it] }
            UmProfile(
                id = p[".id"].orEmpty(), name = name, nameForUsers = p["name-for-users"].orEmpty(),
                price = p["price"]?.toDoubleOrNull() ?: 0.0,
                validitySec = RouterOsTimeParser.parseDurationSeconds(p["validity"]),
                startsAt = p["starts-at"].orEmpty(),
                limitationId = lim?.get(".id"), limitationName = limName,
                transferLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("transfer-limit")),
                uptimeLimitSec = RouterOsTimeParser.parseDurationSeconds(lim?.get("uptime-limit")),
                downloadLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("download-limit")),
                uploadLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("upload-limit"))
            )
        }
    }

    fun saveProfile(
        existing: UmProfile?, customer: String, name: String, price: Double,
        validitySec: Long, transferLimitBytes: Long, uptimeLimitSec: Long
    ) {
        val validity = RouterOsTimeParser.formatDuration(validitySec)
        val uptime = RouterOsTimeParser.formatDuration(uptimeLimitSec)
        val priceText = if (price % 1.0 == 0.0) price.toLong().toString() else price.toString()
        if (existing == null) {
            val limName = "${name}_limit"
            client.write(listOf("$UM/profile/limitation/add", "=name=$limName", "=owner=$customer",
                "=transfer-limit=$transferLimitBytes", "=download-limit=0", "=upload-limit=0", "=uptime-limit=$uptime"))
            client.write(listOf("$UM/profile/add", "=name=$name", "=name-for-users=$name", "=owner=$customer",
                "=price=$priceText", "=starts-at=logon", "=validity=$validity", "=override-shared-users=off"))
            client.write(listOf("$UM/profile/profile-limitation/add", "=profile=$name", "=limitation=$limName",
                "=from-time=0s", "=till-time=23h59m59s", "=weekdays=sunday,monday,tuesday,wednesday,thursday,friday,saturday"))
        } else {
            client.write(listOf("$UM/profile/set", "=.id=${existing.id}", "=price=$priceText", "=validity=$validity"))
            if (!existing.limitationId.isNullOrBlank()) {
                client.write(listOf("$UM/profile/limitation/set", "=.id=${existing.limitationId}",
                    "=transfer-limit=$transferLimitBytes", "=uptime-limit=$uptime"))
            }
        }
    }

    /**
     * Creates (once) a profile whose limits equal what is LEFT on a consumed card, so a restored card
     * continues with its remaining balance. Price is 0 so that it is never counted as a new sale.
     */
    fun ensureRemainderProfile(
        customer: String, base: UmProfile, remainingBytes: Long, remainingUptimeSec: Long, remainingValiditySec: Long
    ): String {
        val mb = remainingBytes / (1024 * 1024)
        val min = remainingUptimeSec / 60
        val vh = remainingValiditySec / 3600
        val name = "R_${base.name}_${mb}M_${min}m_${vh}h".take(60)
        val existing = profiles().firstOrNull { it.name == name }
        if (existing != null) return name
        val limName = "${name}_limit"
        client.write(listOf("$UM/profile/limitation/add", "=name=$limName", "=owner=$customer",
            "=transfer-limit=${if (base.transferLimitBytes > 0) remainingBytes else 0}",
            "=download-limit=0", "=upload-limit=0",
            "=uptime-limit=${RouterOsTimeParser.formatDuration(if (base.uptimeLimitSec > 0) remainingUptimeSec else 0)}"))
        client.write(listOf("$UM/profile/add", "=name=$name", "=name-for-users=${base.nameForUsers.ifBlank { base.name }}",
            "=owner=$customer", "=price=0", "=starts-at=logon",
            "=validity=${RouterOsTimeParser.formatDuration(if (base.validitySec > 0) remainingValiditySec else 0)}",
            "=override-shared-users=off"))
        client.write(listOf("$UM/profile/profile-limitation/add", "=profile=$name", "=limitation=$limName",
            "=from-time=0s", "=till-time=23h59m59s", "=weekdays=sunday,monday,tuesday,wednesday,thursday,friday,saturday"))
        return name
    }

    // ------------------------------------------------------------------ users

    private val USER_PROPLIST =
        "=.proplist=.id,customer,username,name,password,actual-profile,shared-users,caller-id,comment,disabled," +
            "uptime-used,download-used,upload-used,last-seen,active-sessions"

    private fun toUser(a: Map<String, String>) = UmUser(
        id = a[".id"].orEmpty(),
        username = a["username"] ?: a["name"].orEmpty(),
        password = a["password"].orEmpty(),
        customer = a["customer"].orEmpty(),
        actualProfile = a["actual-profile"].orEmpty(),
        sharedUsers = a["shared-users"]?.toIntOrNull() ?: 1,
        callerId = a["caller-id"].orEmpty(),
        comment = a["comment"].orEmpty(),
        disabled = RouterOsTimeParser.parseBool(a["disabled"]),
        uptimeUsedSec = RouterOsTimeParser.parseDurationSeconds(a["uptime-used"]),
        downloadUsed = a["download-used"]?.toLongOrNull() ?: 0L,
        uploadUsed = a["upload-used"]?.toLongOrNull() ?: 0L,
        lastSeenRaw = a["last-seen"].orEmpty(),
        activeSessions = a["active-sessions"]?.toIntOrNull() ?: 0
    )

    fun users(timeoutMs: Int = 60000): List<UmUser> {
        val out = ArrayList<UmUser>()
        client.stream(listOf("$UM/user/print", USER_PROPLIST), timeoutMs) { out.add(toUser(it)) }
        return out
    }

    fun findUser(username: String): UmUser? {
        val rows = try {
            client.read(listOf("$UM/user/print", USER_PROPLIST, "?username=$username")).rows
        } catch (e: RouterOsTrapException) {
            client.read(listOf("$UM/user/print", USER_PROPLIST, "?name=$username")).rows
        }
        return rows.firstOrNull()?.let { toUser(it) }
    }

    /** Lightweight: only the names (used to guarantee that generated cards do not exist on the router). */
    fun existingUsernames(timeoutMs: Int = 60000): HashSet<String> {
        val set = HashSet<String>()
        client.stream(listOf("$UM/user/print", "=.proplist=username,name"), timeoutMs) {
            val n = it["username"] ?: it["name"]
            if (!n.isNullOrEmpty()) set.add(n.lowercase())
        }
        return set
    }

    data class UserBrief(val id: String, val comment: String, val actualProfile: String)

    /** Light snapshot username(lowercase) -> brief info; one read for the whole table. */
    fun briefUsers(timeoutMs: Int = 60000): HashMap<String, UserBrief> {
        val map = HashMap<String, UserBrief>()
        client.stream(listOf("$UM/user/print", "=.proplist=.id,username,name,comment,actual-profile"), timeoutMs) {
            val n = it["username"] ?: it["name"]
            if (!n.isNullOrEmpty()) map[n.lowercase()] = UserBrief(it[".id"].orEmpty(), it["comment"].orEmpty(), it["actual-profile"].orEmpty())
        }
        return map
    }

    /** Creates the user (step 1). Never repeated automatically. Returns the router id. */
    fun addUser(
        customer: String, username: String, password: String, sharedUsers: Int,
        bindMacOnFirstUse: Boolean, comment: String
    ): String? {
        val w = arrayListOf(
            "$UM/user/add", "=customer=$customer", "=username=$username", "=password=$password",
            "=shared-users=$sharedUsers"
        )
        if (bindMacOnFirstUse) w.add("=caller-id-bind-on-first-use=yes")
        if (comment.isNotBlank()) w.add("=comment=$comment")
        return client.write(w).done["ret"]
    }

    /** Activates a profile on the user (step 2). Never repeated automatically. */
    fun activateProfile(customer: String, username: String, profile: String) {
        client.write(listOf("$UM/user/create-and-activate-profile", "=numbers=$username", "=customer=$customer", "=profile=$profile"))
    }

    fun removeUser(id: String) {
        client.write(listOf("$UM/user/remove", "=.id=$id"))
    }

    // ------------------------------------------------------------------ sessions

    private val SESSION_PROPLIST =
        "=.proplist=user,from-time,till-time,uptime,download,upload,nas-port-id,host-ip,user-ip,calling-station-id,active,status"

    /**
     * Streams the session table and aggregates it per username inside the app (no big list kept in memory).
     * Sessions that consumed nothing (never used) are ignored.
     */
    fun aggregateSessions(
        clockOffsetMs: Long, tz: TimeZone, isCancelled: () -> Boolean = { false }, timeoutMs: Int = 120000
    ): Map<String, SessionUse> {
        val map = HashMap<String, SessionUse>()
        client.stream(listOf("$UM/session/print", SESSION_PROPLIST), timeoutMs) { a ->
            if (isCancelled()) throw RouterOsException("cancelled")
            val user = a["user"].orEmpty()
            if (user.isEmpty()) return@stream
            val up = RouterOsTimeParser.parseDurationSeconds(a["uptime"])
            val dl = a["download"]?.toLongOrNull() ?: 0L
            val ul = a["upload"]?.toLongOrNull() ?: 0L
            val active = RouterOsTimeParser.parseBool(a["active"])
            if (up == 0L && dl == 0L && ul == 0L && !active) return@stream
            val s = map.getOrPut(user) { SessionUse(user) }
            val from = RouterOsTimeParser.parseDateMillis(a["from-time"], tz)?.minus(clockOffsetMs)
            val till = RouterOsTimeParser.parseDateMillis(a["till-time"], tz)?.minus(clockOffsetMs)
            if (from != null && from < s.firstFromMillis) { s.firstFromMillis = from; s.port = a["nas-port-id"].orEmpty() }
            if (till != null && till > s.lastTillMillis) s.lastTillMillis = till
            s.downloadBytes += dl; s.uploadBytes += ul; s.uptimeSec += up; s.sessionCount++
            if (active) s.active = true
        }
        return map
    }

    fun activeSessions(): List<ActiveSession> {
        val rows = client.read(listOf("$UM/session/print", SESSION_PROPLIST, "?active=yes"), 60000).rows
        return rows.map {
            ActiveSession(
                username = it["user"].orEmpty(),
                hostIp = it["host-ip"] ?: it["user-ip"].orEmpty(),
                mac = it["calling-station-id"].orEmpty(),
                fromRaw = it["from-time"].orEmpty(),
                uptimeSec = RouterOsTimeParser.parseDurationSeconds(it["uptime"]),
                downloadBytes = it["download"]?.toLongOrNull() ?: 0L,
                uploadBytes = it["upload"]?.toLongOrNull() ?: 0L
            )
        }
    }

    // ------------------------------------------------------------------ maintenance

    /** Saves a User Manager database backup file on the router flash. */
    fun databaseSave(name: String) {
        client.write(listOf("$UM/database/save", "=name=$name"), 120000)
    }

    /** Rebuilds the User Manager database. Long running (needs free flash space). Never repeated automatically. */
    fun databaseRebuild() {
        client.write(listOf("$UM/database/rebuild"), 300000)
    }

    /** Reboots the router. The connection is closed by the router, which is the expected "success". */
    fun reboot() {
        try {
            client.write(listOf("/system/reboot"), 10000)
        } catch (e: RouterOsAmbiguousWriteException) {
            // expected: the router drops the connection while rebooting
        }
    }
}
