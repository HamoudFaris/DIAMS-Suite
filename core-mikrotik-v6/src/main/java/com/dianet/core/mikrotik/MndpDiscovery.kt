package com.dianet.core.mikrotik

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

data class DiscoveredRouter(val ip: String, val identity: String, val board: String)

object MndpDiscovery {
    suspend fun discover(timeoutMs: Int = 2500): List<DiscoveredRouter> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, DiscoveredRouter>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(5678).apply {
                broadcast = true
                soTimeout = timeoutMs
            }
            val probe = byteArrayOf(0, 0, 0, 0)
            socket.send(DatagramPacket(probe, probe.size, InetAddress.getByName("255.255.255.255"), 5678))

            val buf = ByteArray(1500)
            val endTime = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < endTime) {
                val pkt = DatagramPacket(buf, buf.size)
                socket.receive(pkt)
                val ip = pkt.address?.hostAddress ?: continue
                val parsed = parseTlv(pkt.data, pkt.length)
                if (parsed.isEmpty()) continue   // our own probe / non-MNDP packet
                found[ip] = DiscoveredRouter(ip = ip, identity = parsed[5] ?: "MikroTik", board = parsed[12] ?: "")
            }
        } catch (_: Exception) {
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
        found.values.toList()
    }

    private fun parseTlv(data: ByteArray, length: Int): Map<Int, String> {
        val map = mutableMapOf<Int, String>()
        var i = 4
        while (i + 4 <= length) {
            val type = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            val len = ((data[i + 2].toInt() and 0xFF) shl 8) or (data[i + 3].toInt() and 0xFF)
            i += 4
            if (i + len > length) break
            if (type == 5 || type == 12) map[type] = String(data, i, len, Charsets.UTF_8)
            else if (type == 1 && len == 6) map[type] = "mac"
            i += len
        }
        return map
    }
}