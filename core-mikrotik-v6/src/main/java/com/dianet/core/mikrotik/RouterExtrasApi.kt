package com.dianet.core.mikrotik

/** Hotspot, devices, blocked lists and system helpers. Blocking functions. */
class RouterExtrasApi(private val client: RouterOsClient) {

    // ------------------------------------------------------------------ hotspot users

    fun hotspotProfiles(): List<String> =
        client.read(listOf("/ip/hotspot/user/profile/print", "=.proplist=name")).rows.mapNotNull { it["name"] }

    fun hotspotServers(): List<String> =
        client.read(listOf("/ip/hotspot/print", "=.proplist=name")).rows.mapNotNull { it["name"] }

    fun hotspotUsers(): List<HotspotUser> {
        val out = ArrayList<HotspotUser>()
        client.stream(
            listOf("/ip/hotspot/user/print",
                "=.proplist=.id,name,password,profile,limit-uptime,limit-bytes-total,uptime,bytes-in,bytes-out,comment,disabled"),
            60000
        ) {
            out.add(HotspotUser(
                id = it[".id"].orEmpty(), name = it["name"].orEmpty(), password = it["password"].orEmpty(),
                profile = it["profile"].orEmpty(),
                limitUptimeSec = RouterOsTimeParser.parseDurationSeconds(it["limit-uptime"]),
                limitBytesTotal = RouterOsTimeParser.parseBytes(it["limit-bytes-total"]),
                uptimeSec = RouterOsTimeParser.parseDurationSeconds(it["uptime"]),
                bytesIn = it["bytes-in"]?.toLongOrNull() ?: 0L, bytesOut = it["bytes-out"]?.toLongOrNull() ?: 0L,
                comment = it["comment"].orEmpty(), disabled = RouterOsTimeParser.parseBool(it["disabled"])
            ))
        }
        return out
    }

    fun hotspotUserExists(name: String): Boolean =
        client.read(listOf("/ip/hotspot/user/print", "=.proplist=.id", "?name=$name")).rows.isNotEmpty()

    /** (router id, comment) of a hotspot user, or null. */
    fun hotspotFind(name: String): Pair<String, String>? =
        client.read(listOf("/ip/hotspot/user/print", "=.proplist=.id,comment", "?name=$name")).rows.firstOrNull()
            ?.let { (it[".id"] ?: "") to (it["comment"] ?: "") }

    /** Never repeated automatically. Returns the router id. */
    fun hotspotUserAdd(
        name: String, password: String, profile: String, server: String?,
        limitUptimeSec: Long, limitBytesTotal: Long, comment: String
    ): String? {
        val w = arrayListOf("/ip/hotspot/user/add", "=name=$name", "=password=$password", "=profile=$profile")
        if (!server.isNullOrBlank() && server != "all") w.add("=server=$server")
        if (limitUptimeSec > 0) w.add("=limit-uptime=${RouterOsTimeParser.formatDuration(limitUptimeSec)}")
        if (limitBytesTotal > 0) w.add("=limit-bytes-total=$limitBytesTotal")
        if (comment.isNotBlank()) w.add("=comment=$comment")
        return client.write(w).done["ret"]
    }

    fun hotspotUserRemove(id: String) { client.write(listOf("/ip/hotspot/user/remove", "=.id=$id")) }

    fun hotspotActive(): List<HotspotActive> =
        client.read(listOf("/ip/hotspot/active/print", "=.proplist=user,address,mac-address,uptime,bytes-in,bytes-out,server"), 60000)
            .rows.map {
                HotspotActive(
                    user = it["user"].orEmpty(), address = it["address"].orEmpty(), mac = it["mac-address"].orEmpty(),
                    uptimeSec = RouterOsTimeParser.parseDurationSeconds(it["uptime"]),
                    bytesIn = it["bytes-in"]?.toLongOrNull() ?: 0L, bytesOut = it["bytes-out"]?.toLongOrNull() ?: 0L,
                    server = it["server"].orEmpty()
                )
            }

    fun hotspotKick(user: String) {
        val id = client.read(listOf("/ip/hotspot/active/print", "=.proplist=.id", "?user=$user")).rows.firstOrNull()?.get(".id") ?: return
        client.write(listOf("/ip/hotspot/active/remove", "=.id=$id"))
    }

    // ------------------------------------------------------------------ devices (ARP + DHCP + hotspot host + neighbors)

    /** Connected devices joined by MAC address so each IP gets a readable name when one is known. */
    fun devices(): List<DeviceRow> {
        class Acc { var ip = ""; var name = ""; val sources = LinkedHashSet<String>(); var extra = "" }
        val byMac = LinkedHashMap<String, Acc>()
        fun acc(mac: String) = byMac.getOrPut(mac.uppercase()) { Acc() }

        runCatching {
            client.read(listOf("/ip/arp/print", "=.proplist=address,mac-address,interface,complete,disabled"), 30000).rows.forEach {
                val mac = it["mac-address"].orEmpty(); if (mac.isEmpty()) return@forEach
                val a = acc(mac); a.ip = it["address"].orEmpty(); a.sources.add("ARP"); a.extra = it["interface"].orEmpty()
            }
        }
        runCatching {
            client.read(listOf("/ip/dhcp-server/lease/print", "=.proplist=address,mac-address,host-name,comment,status"), 30000).rows.forEach {
                val mac = it["mac-address"].orEmpty(); if (mac.isEmpty()) return@forEach
                val a = acc(mac)
                if (a.ip.isEmpty()) a.ip = it["address"].orEmpty()
                val n = it["host-name"].orEmpty().ifEmpty { it["comment"].orEmpty() }
                if (n.isNotEmpty() && a.name.isEmpty()) a.name = n
                a.sources.add("DHCP")
            }
        }
        runCatching {
            client.read(listOf("/ip/hotspot/host/print", "=.proplist=address,mac-address,comment,authorized,bypassed"), 30000).rows.forEach {
                val mac = it["mac-address"].orEmpty(); if (mac.isEmpty()) return@forEach
                val a = acc(mac)
                if (a.ip.isEmpty()) a.ip = it["address"].orEmpty()
                val c = it["comment"].orEmpty()
                if (c.isNotEmpty() && a.name.isEmpty()) a.name = c
                a.sources.add("Hotspot")
            }
        }
        runCatching {
            client.read(listOf("/ip/neighbor/print", "=.proplist=address,mac-address,identity,platform,interface"), 30000).rows.forEach {
                val mac = it["mac-address"].orEmpty(); if (mac.isEmpty()) return@forEach
                val a = acc(mac)
                if (a.ip.isEmpty()) a.ip = it["address"].orEmpty()
                val n = it["identity"].orEmpty()
                if (n.isNotEmpty() && a.name.isEmpty()) a.name = n
                a.sources.add("Neighbor")
            }
        }
        return byMac.map { (mac, a) -> DeviceRow(a.ip, mac, a.name, a.sources.joinToString("+"), a.extra) }
    }

    // ------------------------------------------------------------------ blocked

    fun blocked(): List<BlockedRow> {
        val out = ArrayList<BlockedRow>()
        runCatching {
            client.read(listOf("/ip/hotspot/ip-binding/print", "=.proplist=.id,address,mac-address,type,comment", "?type=blocked"), 30000).rows.forEach {
                out.add(BlockedRow("hotspot-binding", it["mac-address"].orEmpty().ifEmpty { it["address"].orEmpty() }, it["comment"].orEmpty(), it[".id"].orEmpty()))
            }
        }
        runCatching {
            client.read(listOf("/ip/firewall/address-list/print", "=.proplist=.id,list,address,comment,timeout"), 30000).rows
                .filter { it["list"].orEmpty().contains("block", ignoreCase = true) }
                .forEach { out.add(BlockedRow("address-list:${it["list"]}", it["address"].orEmpty(), it["comment"].orEmpty(), it[".id"].orEmpty())) }
        }
        return out
    }

    fun unblock(row: BlockedRow) {
        if (row.id.isEmpty()) return
        if (row.kind == "hotspot-binding") client.write(listOf("/ip/hotspot/ip-binding/remove", "=.id=${row.id}"))
        else client.write(listOf("/ip/firewall/address-list/remove", "=.id=${row.id}"))
    }

    fun blockMac(mac: String, comment: String) {
        client.write(listOf("/ip/hotspot/ip-binding/add", "=mac-address=$mac", "=type=blocked", "=comment=$comment"))
    }

    // ------------------------------------------------------------------ broadband (PPP)

    fun pppActive(): List<Map<String, String>> =
        client.read(listOf("/ppp/active/print", "=.proplist=name,service,caller-id,address,uptime"), 30000).rows
}
