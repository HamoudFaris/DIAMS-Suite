package com.dianet.core.mikrotik

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class RouterInfoModel(
    val identity: String,
    val version: String,
    val boardName: String,
    val cpuLoad: Int,
    val freeMemoryBytes: Long,
    val totalMemoryBytes: Long,
    val uptime: String
)

data class UmProfileModel(
    val id: String,
    val name: String,
    val price: Double,
    val validity: String,
    val downloadLimitBytes: Long,
    val uploadLimitBytes: Long,
    val transferLimitBytes: Long,
    val uptimeLimit: String,
    val limitationId: String?,
    val limitationName: String?
)

data class UmUserModel(
    val id: String,
    val customer: String,
    val username: String,
    val password: String,
    val actualProfile: String,
    val sharedUsers: Int,
    val callerId: String,
    val downloadUsed: Long,
    val uploadUsed: Long,
    val uptimeUsedSec: Long,
    val comment: String,
    val disabled: Boolean,
    val endTime: String
) {
    val isUnused: Boolean get() = uptimeUsedSec == 0L && downloadUsed == 0L && uploadUsed == 0L
    val isUsedOrActive: Boolean get() = !isUnused
}

data class UmSessionModel(
    val id: String,
    val username: String,
    val nasPortId: String,
    val fromTimeRaw: String,
    val fromTimeMillis: Long,
    val tillTimeRaw: String,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val uptimeSec: Long,
    val userIp: String,
    val callingStationId: String,
    val active: Boolean
)

data class NeighborDeviceModel(
    val identity: String,
    val interfaceName: String,
    val address: String,
    val macAddress: String,
    val platform: String,
    val board: String
)

data class IpBindingModel(
    val id: String,
    val macAddress: String,
    val address: String,
    val toAddress: String,
    val server: String,
    val type: String,
    val comment: String
)

data class SequentialProgress(
    val processedCount: Int,
    val totalCount: Int,
    val lastUsername: String,
    val succeeded: Boolean,
    val errorMessage: String? = null
)

class RouterOsV6Repository(private val client: RouterOsV6Client) {

    suspend fun verifyApiServiceEnabled(): Boolean {
        val res = client.execute(listOf("/ip/service/print", "?name=api"))
        val row = res.firstOrNull { it.type == "!re" } ?: return true
        return row.attributes["disabled"] != "true"
    }

    suspend fun fetchRouterInfo(): RouterInfoModel {
        val res = client.execute(listOf("/system/resource/print"))
            .firstOrNull { it.type == "!re" }?.attributes ?: emptyMap()
        val id = client.execute(listOf("/system/identity/print"))
            .firstOrNull { it.type == "!re" }?.attributes?.get("name") ?: "MikroTik"
        return RouterInfoModel(
            identity = id,
            version = res["version"] ?: "6.x",
            boardName = res["board-name"] ?: "",
            cpuLoad = res["cpu-load"]?.toIntOrNull() ?: 0,
            freeMemoryBytes = res["free-memory"]?.toLongOrNull() ?: 0L,
            totalMemoryBytes = res["total-memory"]?.toLongOrNull() ?: 0L,
            uptime = res["uptime"] ?: "0s"
        )
    }

    suspend fun fetchDefaultCustomer(): String {
        val list = client.execute(listOf("/tool/user-manager/customer/print", "=.proplist=login"))
            .filter { it.type == "!re" }
        return list.firstOrNull()?.attributes?.get("login") ?: "admin"
    }

    suspend fun fetchUmProfiles(): List<UmProfileModel> {
        val profs = client.execute(
            listOf("/tool/user-manager/profile/print", "=.proplist=.id,name,price,validity,name-for-users")
        ).filter { it.type == "!re" }
        val limits = client.execute(
            listOf("/tool/user-manager/profile/limitation/print", "=.proplist=.id,name,download-limit,upload-limit,transfer-limit,uptime-limit")
        ).filter { it.type == "!re" }.associateBy { it.attributes["name"].orEmpty() }
        val links = client.execute(
            listOf("/tool/user-manager/profile/profile-limitation/print", "=.proplist=profile,limitation")
        ).filter { it.type == "!re" }
            .associate { (it.attributes["profile"] ?: "") to (it.attributes["limitation"] ?: "") }

        return profs.map { p ->
            val name = p.attributes["name"].orEmpty()
            val limName = links[name]
            val lim = limName?.let { limits[it]?.attributes }
            UmProfileModel(
                id = p.attributes[".id"].orEmpty(),
                name = name,
                price = p.attributes["price"]?.toDoubleOrNull() ?: 0.0,
                validity = p.attributes["validity"] ?: "0s",
                downloadLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("download-limit")),
                uploadLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("upload-limit")),
                transferLimitBytes = RouterOsTimeParser.parseBytes(lim?.get("transfer-limit")),
                uptimeLimit = lim?.get("uptime-limit") ?: "0s",
                limitationId = lim?.get(".id"),
                limitationName = limName
            )
        }
    }

    suspend fun fetchUmUsers(): List<UmUserModel> {
        val rows = client.execute(
            listOf(
                "/tool/user-manager/user/print",
                "=.proplist=.id,customer,username,password,actual-profile,shared-users,caller-id,download-used,upload-used,uptime-used,comment,disabled,end-time"
            )
        ).filter { it.type == "!re" }

        return rows.map { s ->
            val a = s.attributes
            UmUserModel(
                id = a[".id"].orEmpty(),
                customer = a["customer"] ?: "admin",
                username = a["username"].orEmpty(),
                password = a["password"].orEmpty(),
                actualProfile = a["actual-profile"].orEmpty(),
                sharedUsers = a["shared-users"]?.toIntOrNull() ?: 1,
                callerId = a["caller-id"].orEmpty(),
                downloadUsed = a["download-used"]?.toLongOrNull() ?: 0L,
                uploadUsed = a["upload-used"]?.toLongOrNull() ?: 0L,
                uptimeUsedSec = RouterOsTimeParser.parseDurationSeconds(a["uptime-used"]),
                comment = a["comment"].orEmpty(),
                disabled = a["disabled"] == "true",
                endTime = a["end-time"].orEmpty()
            )
        }
    }

    suspend fun addUmVouchersSequentially(
        customer: String,
        profileName: String,
        vouchers: List<Triple<String, String, String>>,
        sharedUsers: Int,
        bindOnFirstUse: Boolean,
        throttleDelayMs: Long = 80L,
        isCancelled: () -> Boolean,
        onStep: suspend (SequentialProgress) -> Unit
    ) {
        val effectiveBind = bindOnFirstUse && sharedUsers == 1
        vouchers.forEachIndexed { index, (username, password, comment) ->
            if (isCancelled()) throw CancellationException("طھظ… ط¥ظٹظ‚ط§ظپ ط§ظ„ط¥ط¶ط§ظپط© ظ…ظ† ط§ظ„ظ…ط³طھط®ط¯ظ…")

            val addArgs = mutableListOf(
                "/tool/user-manager/user/add",
                "=customer=$customer",
                "=username=$username",
                "=password=$password",
                "=shared-users=$sharedUsers",
                "=disabled=no"
            )
            if (comment.isNotBlank()) addArgs.add("=comment=$comment")
            if (effectiveBind) addArgs.add("=caller-id=bind")

            val addReply = client.execute(addArgs)
            val createdId = addReply.firstOrNull { it.type == "!done" }?.attributes?.get("ret")

            try {
                client.execute(
                    listOf(
                        "/tool/user-manager/user/create-and-activate-profile",
                        "=customer=$customer",
                        "=profile=$profileName",
                        "=numbers=$username"
                    )
                )
            } catch (e: Exception) {
                try {
                    delay(200)
                    client.execute(
                        listOf(
                            "/tool/user-manager/user/create-and-activate-profile",
                            "=customer=$customer",
                            "=profile=$profileName",
                            "=numbers=$username"
                        )
                    )
                } catch (e2: Exception) {
                    if (!createdId.isNullOrBlank()) {
                        runCatching { client.execute(listOf("/tool/user-manager/user/remove", "=.id=$createdId")) }
                    }
                    onStep(SequentialProgress(index, vouchers.size, username, false, e2.message))
                    throw e2
                }
            }

            onStep(SequentialProgress(index + 1, vouchers.size, username, true))
            if (throttleDelayMs > 0) delay(throttleDelayMs)
        }
    }

    suspend fun removeUmUsersSequentially(
        ids: List<String>,
        isCancelled: () -> Boolean,
        onRemoved: suspend (removedCount: Int, total: Int) -> Unit
    ): Int {
        var removed = 0
        for (id in ids) {
            if (isCancelled()) break
            client.execute(listOf("/tool/user-manager/user/remove", "=.id=$id"))
            removed++
            onRemoved(removed, ids.size)
            delay(40L)
        }
        return removed
    }

    suspend fun saveOrUpdateUmProfile(
        existingProfile: UmProfileModel?,
        customer: String,
        name: String,
        price: Double,
        validity: String,
        transferLimitBytes: Long,
        uptimeLimit: String
    ) {
        if (existingProfile == null) {
            val limName = "${name}_limit"
            client.execute(
                listOf(
                    "/tool/user-manager/profile/limitation/add",
                    "=name=$limName",
                    "=owner=$customer",
                    "=transfer-limit=$transferLimitBytes",
                    "=download-limit=0",
                    "=upload-limit=0",
                    "=uptime-limit=$uptimeLimit"
                )
            )
            client.execute(
                listOf(
                    "/tool/user-manager/profile/add",
                    "=name=$name",
                    "=name-for-users=$name",
                    "=owner=$customer",
                    "=price=${price.toInt()}",
                    "=starts-at=logon",
                    "=validity=$validity",
                    "=override-shared-users=off"
                )
            )
            client.execute(
                listOf(
                    "/tool/user-manager/profile/profile-limitation/add",
                    "=profile=$name",
                    "=limitation=$limName",
                    "=from-time=0s",
                    "=till-time=23h59m59s",
                    "=weekdays=sunday,monday,tuesday,wednesday,thursday,friday,saturday"
                )
            )
        } else {
            client.execute(
                listOf(
                    "/tool/user-manager/profile/set",
                    "=.id=${existingProfile.id}",
                    "=name=$name",
                    "=name-for-users=$name",
                    "=price=${price.toInt()}",
                    "=validity=$validity"
                )
            )
            if (!existingProfile.limitationId.isNullOrBlank()) {
                client.execute(
                    listOf(
                        "/tool/user-manager/profile/limitation/set",
                        "=.id=${existingProfile.limitationId}",
                        "=transfer-limit=$transferLimitBytes",
                        "=uptime-limit=$uptimeLimit"
                    )
                )
            }
        }
    }

    suspend fun fetchUmSessionsOnDemand(): List<UmSessionModel> {
        val rows = client.execute(
            listOf(
                "/tool/user-manager/session/print",
                "=.proplist=.id,user,nas-port-id,from-time,till-time,download,upload,uptime,user-ip,calling-station-id,active"
            )
        ).filter { it.type == "!re" }

        return rows.map { s ->
            val a = s.attributes
            val fromRaw = a["from-time"].orEmpty()
            UmSessionModel(
                id = a[".id"].orEmpty(),
                username = a["user"].orEmpty(),
                nasPortId = a["nas-port-id"] ?: "-",
                fromTimeRaw = fromRaw,
                fromTimeMillis = RouterOsTimeParser.parseRosDateMillis(fromRaw) ?: 0L,
                tillTimeRaw = a["till-time"].orEmpty(),
                downloadBytes = a["download"]?.toLongOrNull() ?: 0L,
                uploadBytes = a["upload"]?.toLongOrNull() ?: 0L,
                uptimeSec = RouterOsTimeParser.parseDurationSeconds(a["uptime"]),
                userIp = a["user-ip"].orEmpty(),
                callingStationId = a["calling-station-id"].orEmpty(),
                active = a["active"] == "true"
            )
        }
    }

    suspend fun rebuildUmDatabase() { client.execute(listOf("/tool/user-manager/database/rebuild")) }
    suspend fun backupUmDatabase(backupName: String) { client.execute(listOf("/tool/user-manager/database/save", "=name=$backupName")) }
    suspend fun backupRouterConfig(backupName: String) { client.execute(listOf("/system/backup/save", "=name=$backupName")) }
    suspend fun rebootRouter() { client.execute(listOf("/system/reboot")) }

    suspend fun fetchBroadcastDevicesOnDemand(): List<NeighborDeviceModel> {
        val neighbors = client.execute(
            listOf("/ip/neighbor/print", "=.proplist=identity,interface,address,mac-address,platform,board")
        ).filter { it.type == "!re" }
        val hosts = client.execute(
            listOf("/ip/hotspot/host/print", "=.proplist=mac-address,address,comment")
        ).filter { it.type == "!re" }.associateBy { it.attributes["mac-address"]?.uppercase().orEmpty() }

        return neighbors.map { n ->
            val a = n.attributes
            val mac = a["mac-address"].orEmpty()
            val matchedHost = hosts[mac.uppercase()]?.attributes
            NeighborDeviceModel(
                identity = a["identity"]?.ifBlank { matchedHost?.get("comment") ?: "ط¬ظ‡ط§ط² ط¨ط«" } ?: "ط¬ظ‡ط§ط² ط¨ط«",
                interfaceName = a["interface"] ?: "-",
                address = a["address"]?.ifBlank { matchedHost?.get("address") ?: "-" } ?: "-",
                macAddress = mac,
                platform = a["platform"].orEmpty(),
                board = a["board"].orEmpty()
            )
        }
    }

    suspend fun fetchIpBindingsOnDemand(): List<IpBindingModel> {
        return client.execute(
            listOf("/ip/hotspot/ip-binding/print", "=.proplist=.id,mac-address,address,to-address,server,type,comment")
        ).filter { it.type == "!re" }.map { s ->
            val a = s.attributes
            IpBindingModel(
                id = a[".id"].orEmpty(),
                macAddress = a["mac-address"].orEmpty(),
                address = a["address"].orEmpty(),
                toAddress = a["to-address"].orEmpty(),
                server = a["server"] ?: "all",
                type = a["type"] ?: "regular",
                comment = a["comment"].orEmpty()
            )
        }
    }

    suspend fun addHotspotUser(username: String, password: String, profile: String, limitUptime: String, limitBytesTotal: Long, comment: String) {
        client.execute(
            listOf(
                "/ip/hotspot/user/add",
                "=name=$username",
                "=password=$password",
                "=profile=$profile",
                "=limit-uptime=$limitUptime",
                "=limit-bytes-total=$limitBytesTotal",
                "=comment=$comment"
            )
        )
    }

    suspend fun fetchHotspotUsers(): List<Map<String, String>> =
        client.execute(listOf("/ip/hotspot/user/print")).filter { it.type == "!re" }.map { it.attributes }

    suspend fun addBroadbandSubscriberViaUm(customer: String, account: String, password: String, profileName: String, comment: String) {
        client.execute(
            listOf(
                "/tool/user-manager/user/add",
                "=customer=$customer",
                "=username=$account",
                "=password=$password",
                "=shared-users=1",
                "=comment=PPPOE|$comment"
            )
        )
        client.execute(
            listOf(
                "/tool/user-manager/user/create-and-activate-profile",
                "=customer=$customer",
                "=profile=$profileName",
                "=numbers=$account"
            )
        )
    }
}