package com.dianet.core.mikrotik

data class RouterResource(
    val identity: String,
    val version: String,
    val boardName: String,
    val uptime: String,
    val cpuLoad: Int,
    val freeMemoryBytes: Long,
    val totalMemoryBytes: Long,
    val freeHddBytes: Long,
    val totalHddBytes: Long
)

data class UmProfile(
    val id: String,
    val name: String,
    val nameForUsers: String,
    val price: Double,
    val validitySec: Long,
    val startsAt: String,
    val limitationId: String?,
    val limitationName: String?,
    val transferLimitBytes: Long,
    val uptimeLimitSec: Long,
    val downloadLimitBytes: Long,
    val uploadLimitBytes: Long
)

data class UmUser(
    val id: String,
    val username: String,
    val password: String,
    val customer: String,
    val actualProfile: String,
    val sharedUsers: Int,
    val callerId: String,
    val comment: String,
    val disabled: Boolean,
    val uptimeUsedSec: Long,
    val downloadUsed: Long,
    val uploadUsed: Long,
    val lastSeenRaw: String,
    val activeSessions: Int
) {
    val totalBytesUsed: Long get() = downloadUsed + uploadUsed
    /** The card was logged-in at least once. */
    val wasUsed: Boolean get() = uptimeUsedSec > 0 || downloadUsed > 0 || uploadUsed > 0 || activeSessions > 0
}

/** Aggregated usage of one username built from the router's session table. */
class SessionUse(val username: String) {
    var firstFromMillis: Long = Long.MAX_VALUE
    var lastTillMillis: Long = 0L
    var downloadBytes: Long = 0L
    var uploadBytes: Long = 0L
    var uptimeSec: Long = 0L
    var sessionCount: Int = 0
    var port: String = ""
    var active: Boolean = false
}

data class ActiveSession(
    val username: String,
    val hostIp: String,
    val mac: String,
    val fromRaw: String,
    val uptimeSec: Long,
    val downloadBytes: Long,
    val uploadBytes: Long
)

data class HotspotUser(
    val id: String, val name: String, val password: String, val profile: String,
    val limitUptimeSec: Long, val limitBytesTotal: Long, val uptimeSec: Long, val bytesIn: Long, val bytesOut: Long,
    val comment: String, val disabled: Boolean
)

data class HotspotActive(
    val user: String, val address: String, val mac: String, val uptimeSec: Long,
    val bytesIn: Long, val bytesOut: Long, val server: String
)

data class DeviceRow(
    val ip: String, val mac: String, val name: String, val source: String, val extra: String
)

data class BlockedRow(val kind: String, val target: String, val comment: String, val id: String)

data class AddCardResult(val routerId: String?, val createdNow: Boolean)
