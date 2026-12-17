package com.dianet.core.mikrotik

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.net.ssl.SSLSocketFactory

data class ApiSentence(
    val type: String,
    val attributes: Map<String, String>
)

class MikroTikApiException(message: String) : Exception(message)

class RouterOsV6Client {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: OutputStream? = null
    private val mutex = Mutex()

    private var savedHost: String = ""
    private var savedPort: Int = 8728
    private var savedUser: String = ""
    private var savedPass: String = ""
    private var savedSsl: Boolean = false

    val isConnected: Boolean
        get() = socket?.let { it.isConnected && !it.isClosed } == true

    suspend fun connectAndLogin(
        host: String,
        port: Int,
        username: String,
        password: String,
        useSsl: Boolean = (port == 8729),
        timeoutMs: Int = 8000
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            savedHost = host
            savedPort = port
            savedUser = username
            savedPass = password
            savedSsl = useSsl
            internalOpenAndAuth(timeoutMs)
        }
    }

    private fun internalOpenAndAuth(timeoutMs: Int = 8000) {
        closeInternal()
        val sock: Socket = if (savedSsl) {
            SSLSocketFactory.getDefault().createSocket(savedHost, savedPort)
        } else {
            Socket().apply { connect(InetSocketAddress(savedHost, savedPort), timeoutMs) }
        }
        sock.soTimeout = 20_000
        sock.keepAlive = true
        sock.tcpNoDelay = true
        socket = sock
        input = BufferedInputStream(sock.getInputStream(), 16384)
        output = sock.getOutputStream()

        val res = sendInternal(listOf("/login", "=name=$savedUser", "=password=$savedPass"))
        val ret = res.firstOrNull { it.type == "!done" }?.attributes?.get("ret")
        if (!ret.isNullOrBlank()) {
            val challengeBytes = hexToBytes(ret)
            val md5 = MessageDigest.getInstance("MD5").apply {
                update(0.toByte())
                update(savedPass.toByteArray(Charsets.UTF_8))
                update(challengeBytes)
            }.digest()
            val responseHex = "00" + md5.joinToString("") { "%02x".format(it) }
            sendInternal(listOf("/login", "=name=$savedUser", "=response=$responseHex"))
        }
    }

    suspend fun execute(
        words: List<String>,
        allowAutoReconnect: Boolean = true
    ): List<ApiSentence> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!isConnected) {
                    if (!allowAutoReconnect || savedHost.isBlank()) throw IOException("ط؛ظٹط± ظ…طھطµظ„ ط¨ط§ظ„ط±ط§ظˆطھط±")
                    internalOpenAndAuth()
                }
                sendInternal(words)
            } catch (e: IOException) {
                if (!allowAutoReconnect || savedHost.isBlank()) throw e
                internalOpenAndAuth()
                sendInternal(words)
            }
        }
    }

    private fun sendInternal(words: List<String>): List<ApiSentence> {
        val out = output ?: throw IOException("ظ…ط¬ط±ظ‰ ط§ظ„ط¥ط®ط±ط§ط¬ ظ…ط؛ظ„ظ‚")
        val inp = input ?: throw IOException("ظ…ط¬ط±ظ‰ ط§ظ„ط¥ط¯ط®ط§ظ„ ظ…ط؛ظ„ظ‚")

        val packet = ByteArrayOutputStream()
        for (w in words) {
            val bytes = w.toByteArray(Charsets.UTF_8)
            writeLength(packet, bytes.size)
            packet.write(bytes)
        }
        packet.write(0)
        out.write(packet.toByteArray())
        out.flush()

        val sentences = mutableListOf<ApiSentence>()
        while (true) {
            val sentenceWords = readSentence(inp)
            if (sentenceWords.isEmpty()) continue
            val type = sentenceWords.first()
            val attrs = LinkedHashMap<String, String>()
            for (i in 1 until sentenceWords.size) {
                val w = sentenceWords[i]
                if (w.startsWith("=")) {
                    val eqIdx = w.indexOf('=', 1)
                    if (eqIdx > 1) attrs[w.substring(1, eqIdx)] = w.substring(eqIdx + 1)
                    else attrs[w.substring(1)] = ""
                }
            }
            val sentence = ApiSentence(type, attrs)
            sentences.add(sentence)
            if (type == "!trap") {
                val msg = attrs["message"] ?: "ط®ط·ط£ ظ…ظ† ط§ظ„ط±ط§ظˆطھط±"
                readUntilDone(inp)
                throw MikroTikApiException(msg)
            }
            if (type == "!fatal") throw IOException(attrs["message"] ?: "ط§ظ†ظ‚ط·ط¹ ط§ظ„ط§طھطµط§ظ„")
            if (type == "!done") break
        }
        return sentences
    }

    private fun readUntilDone(inp: BufferedInputStream) {
        while (true) {
            val w = readSentence(inp)
            if (w.firstOrNull() == "!done" || w.firstOrNull() == "!fatal") break
        }
    }

    private fun readSentence(inp: BufferedInputStream): List<String> {
        val list = mutableListOf<String>()
        while (true) {
            val len = readLength(inp)
            if (len == 0) break
            val buf = ByteArray(len)
            var read = 0
            while (read < len) {
                val r = inp.read(buf, read, len - read)
                if (r < 0) throw IOException("ط§ظ†ظ‚ط·ط¹ ط§ظ„ط§طھطµط§ظ„ ط¨ط§ظ„ط±ط§ظˆطھط± (EOF / Broken pipe)")
                read += r
            }
            list.add(String(buf, Charsets.UTF_8))
        }
        return list
    }

    private fun writeLength(out: ByteArrayOutputStream, len: Int) {
        when {
            len < 0x80 -> out.write(len)
            len < 0x4000 -> {
                val v = len or 0x8000
                out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
            }
            len < 0x200000 -> {
                val v = len or 0xC00000
                out.write((v shr 16) and 0xFF); out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
            }
            len < 0x10000000 -> {
                val v = len or 0xE0000000.toInt()
                out.write((v shr 24) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
            }
            else -> {
                out.write(0xF0); out.write((len shr 24) and 0xFF); out.write((len shr 16) and 0xFF); out.write((len shr 8) and 0xFF); out.write(len and 0xFF)
            }
        }
    }

    private fun readLength(inp: BufferedInputStream): Int {
        val c = inp.read()
        if (c < 0) throw IOException("ط§ظ†ظ‚ط·ط¹ ط§ظ„ط§طھطµط§ظ„ ط£ط«ظ†ط§ط، ط§ظ„ظ‚ط±ط§ط،ط©")
        return when {
            (c and 0x80) == 0 -> c
            (c and 0xC0) == 0x80 -> ((c and 0x3F) shl 8) or readByte(inp)
            (c and 0xE0) == 0xC0 -> ((c and 0x1F) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            (c and 0xF0) == 0xE0 -> ((c and 0x0F) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            else -> (readByte(inp) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
        }
    }

    private fun readByte(inp: BufferedInputStream): Int {
        val b = inp.read()
        if (b < 0) throw IOException("ط§ظ†ظ‚ط·ط¹ ط§ظ„ط§طھطµط§ظ„")
        return b
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return out
    }

    fun close() { closeInternal() }
    private fun closeInternal() {
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        input = null; output = null; socket = null
    }
}