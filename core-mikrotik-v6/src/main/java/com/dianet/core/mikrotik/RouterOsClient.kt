package com.dianet.core.mikrotik

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** Base type of every error raised by the RouterOS API layer. */
open class RouterOsException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The router answered with !trap (a normal, well-defined refusal). */
class RouterOsTrapException(
    val trapMessage: String,
    val category: String?,
    val attributes: Map<String, String>
) : RouterOsException(trapMessage)

/** Could not reach / talk to the router BEFORE a command was sent (safe to retry). */
class RouterOsConnectionException(message: String, cause: Throwable? = null) : RouterOsException(message, cause)

/**
 * A WRITE command was sent but the connection failed before the answer arrived.
 * The router may or may not have executed it. The caller MUST verify the router
 * state with a read command before deciding to repeat the write.
 */
class RouterOsAmbiguousWriteException(message: String, cause: Throwable? = null) : RouterOsException(message, cause)

data class ApiResult(val rows: List<Map<String, String>>, val done: Map<String, String>)

/**
 * Minimal, dependency-free RouterOS v6 API client (blocking, thread-safe, one command at a time).
 *
 * Reliability rules:
 *  - read(): may reconnect and repeat ONCE (reads are idempotent).
 *  - write(): is NEVER repeated automatically. An I/O failure becomes RouterOsAmbiguousWriteException.
 */
class RouterOsClient(
    val host: String,
    val port: Int,
    private val username: String,
    private val password: String,
    private val useTls: Boolean = false,
    private val connectTimeoutMs: Int = 8000,
    val defaultReadTimeoutMs: Int = 15000
) : Closeable {

    private val lock = Any()
    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    val isConnected: Boolean
        get() = synchronized(lock) { socket?.let { it.isConnected && !it.isClosed } == true }

    // ---------------------------------------------------------------- connection

    fun connectAndLogin() {
        synchronized(lock) {
            openLocked()
            try {
                loginLocked()
            } catch (e: RouterOsException) {
                closeLocked(); throw e
            } catch (e: IOException) {
                closeLocked(); throw RouterOsConnectionException("login failed: ${e.message}", e)
            }
        }
    }

    private fun ensureConnectedLocked() {
        if (socket?.let { it.isConnected && !it.isClosed } == true) return
        openLocked()
        try {
            loginLocked()
        } catch (e: RouterOsException) {
            closeLocked(); throw e
        } catch (e: IOException) {
            closeLocked(); throw RouterOsConnectionException("login failed: ${e.message}", e)
        }
    }

    private fun openLocked() {
        closeLocked()
        try {
            val raw = Socket()
            raw.tcpNoDelay = true
            raw.keepAlive = true
            raw.connect(InetSocketAddress(host, port), connectTimeoutMs)
            raw.soTimeout = defaultReadTimeoutMs
            val s: Socket = if (useTls) {
                val ctx = SSLContext.getInstance("TLS")
                ctx.init(null, arrayOf<TrustManager>(TrustAllManager), SecureRandom())
                val ssl = ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket
                ssl.soTimeout = defaultReadTimeoutMs
                ssl.startHandshake()
                ssl
            } else raw
            socket = s
            input = BufferedInputStream(s.getInputStream(), 8192)
            output = BufferedOutputStream(s.getOutputStream(), 8192)
        } catch (e: Exception) {
            closeLocked()
            throw RouterOsConnectionException("cannot connect to $host:$port (${e.message})", e)
        }
    }

    private fun loginLocked() {
        val r1 = exchangeLocked(listOf("/login", "=name=$username", "=password=$password"), defaultReadTimeoutMs, null)
        val challenge = r1.done["ret"]
        if (!challenge.isNullOrEmpty()) {
            // RouterOS < 6.43: challenge/response login
            val md = MessageDigest.getInstance("MD5")
            md.update(0.toByte())
            md.update(password.toByteArray(Charsets.UTF_8))
            md.update(hexToBytes(challenge))
            val response = "00" + bytesToHex(md.digest())
            exchangeLocked(listOf("/login", "=name=$username", "=response=$response"), defaultReadTimeoutMs, null)
        }
    }

    override fun close() {
        synchronized(lock) { closeLocked() }
    }

    private fun closeLocked() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null; input = null; output = null
    }

    // ---------------------------------------------------------------- public commands

    /** Idempotent read. Reconnects and repeats once if the connection was lost before any row arrived. */
    fun read(words: List<String>, timeoutMs: Int = defaultReadTimeoutMs): ApiResult {
        val rows = ArrayList<Map<String, String>>()
        val done = stream(words, timeoutMs) { rows.add(it) }
        return ApiResult(rows, done)
    }

    /** Streaming read: rows are handed to [onRow] one by one (memory friendly). Returns the !done attributes. */
    fun stream(words: List<String>, timeoutMs: Int = defaultReadTimeoutMs, onRow: (Map<String, String>) -> Unit): Map<String, String> {
        synchronized(lock) {
            var delivered = 0
            var attempt = 0
            while (true) {
                attempt++
                try {
                    ensureConnectedLocked()
                    val res = exchangeLocked(words, timeoutMs) { delivered++; onRow(it) }
                    return res.done
                } catch (e: RouterOsConnectionException) {
                    closeLocked()
                    if (attempt >= 2 || delivered > 0) throw e
                } catch (e: IOException) {
                    closeLocked()
                    if (attempt >= 2 || delivered > 0) throw RouterOsConnectionException("connection lost: ${e.message}", e)
                }
            }
        }
    }

    /** Non-idempotent command (add/remove/set/activate...). Never sent twice. */
    fun write(words: List<String>, timeoutMs: Int = defaultReadTimeoutMs): ApiResult {
        synchronized(lock) {
            ensureConnectedLocked() // failing here is safe: nothing was sent yet
            try {
                return exchangeLocked(words, timeoutMs, null)
            } catch (e: RouterOsTrapException) {
                throw e
            } catch (e: RouterOsConnectionException) {
                closeLocked()
                throw RouterOsAmbiguousWriteException("outcome unknown for ${words.firstOrNull()}: ${e.message}", e)
            } catch (e: IOException) {
                closeLocked()
                throw RouterOsAmbiguousWriteException("outcome unknown for ${words.firstOrNull()}: ${e.message}", e)
            }
        }
    }

    // ---------------------------------------------------------------- wire protocol

    private fun exchangeLocked(words: List<String>, timeoutMs: Int, onRow: ((Map<String, String>) -> Unit)?): ApiResult {
        val out = output ?: throw RouterOsConnectionException("not connected")
        val inp = input ?: throw RouterOsConnectionException("not connected")
        val sock = socket ?: throw RouterOsConnectionException("not connected")
        try {
            sock.soTimeout = timeoutMs
            for (w in words) writeWord(out, w)
            out.write(0)
            out.flush()

            val rows = ArrayList<Map<String, String>>()
            var trap: RouterOsTrapException? = null
            while (true) {
                val sentence = readSentence(inp)
                if (sentence.isEmpty()) continue
                val type = sentence[0]
                val attrs = parseAttributes(sentence)
                when (type) {
                    "!re" -> if (onRow != null) {
                        try { onRow(attrs) } catch (t: Throwable) { closeLocked(); throw t } // stream is now out of sync
                    } else rows.add(attrs)
                    "!done" -> {
                        if (trap != null) throw trap
                        return ApiResult(rows, attrs)
                    }
                    "!trap" -> if (trap == null) trap = RouterOsTrapException(attrs["message"] ?: "unknown error", attrs["category"], attrs)
                    "!fatal" -> {
                        closeLocked()
                        throw RouterOsConnectionException("router closed the session: ${sentence.drop(1).joinToString(" ")}")
                    }
                    else -> { /* ignore unknown sentence types */ }
                }
            }
        } catch (e: java.net.SocketTimeoutException) {
            closeLocked()
            throw RouterOsConnectionException("read timeout after ${timeoutMs}ms", e)
        }
    }

    private fun parseAttributes(sentence: List<String>): Map<String, String> {
        val m = HashMap<String, String>()
        for (i in 1 until sentence.size) {
            val w = sentence[i]
            if (w.startsWith("=")) {
                val eq = w.indexOf('=', 1)
                if (eq > 0) m[w.substring(1, eq)] = w.substring(eq + 1)
            }
        }
        return m
    }

    private fun writeWord(out: OutputStream, word: String) {
        val bytes = word.toByteArray(Charsets.UTF_8)
        out.write(encodeLength(bytes.size))
        out.write(bytes)
    }

    private fun readSentence(inp: InputStream): List<String> {
        val words = ArrayList<String>()
        while (true) {
            val len = readLength(inp)
            if (len == 0) return words
            val buf = ByteArray(len)
            var off = 0
            while (off < len) {
                val n = inp.read(buf, off, len - off)
                if (n < 0) throw IOException("connection closed by router")
                off += n
            }
            words.add(String(buf, Charsets.UTF_8))
        }
    }

    private fun readByte(inp: InputStream): Int {
        val b = inp.read()
        if (b < 0) throw IOException("connection closed by router")
        return b
    }

    private fun readLength(inp: InputStream): Int {
        val c = readByte(inp)
        return when {
            c and 0x80 == 0 -> c
            c and 0xC0 == 0x80 -> ((c and 0x3F) shl 8) or readByte(inp)
            c and 0xE0 == 0xC0 -> ((c and 0x1F) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            c and 0xF0 == 0xE0 -> ((c and 0x0F) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            else -> (readByte(inp) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
        }
    }

    companion object {
        fun encodeLength(len: Int): ByteArray {
            val o = ByteArrayOutputStream(5)
            when {
                len < 0x80 -> o.write(len)
                len < 0x4000 -> { val v = len or 0x8000; o.write(v shr 8); o.write(v) }
                len < 0x200000 -> { val v = len or 0xC00000; o.write(v shr 16); o.write(v shr 8); o.write(v) }
                len < 0x10000000 -> { val v = len or 0xE0000000.toInt(); o.write(v ushr 24); o.write(v shr 16); o.write(v shr 8); o.write(v) }
                else -> { o.write(0xF0); o.write(len ushr 24); o.write(len shr 16); o.write(len shr 8); o.write(len) }
            }
            return o.toByteArray()
        }

        fun hexToBytes(h: String): ByteArray {
            val out = ByteArray(h.length / 2)
            for (i in out.indices) out[i] = h.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            return out
        }

        fun bytesToHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    }

    /** Router certificates are normally self-signed; traffic stays encrypted but the server is not authenticated. */
    private object TrustAllManager : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
