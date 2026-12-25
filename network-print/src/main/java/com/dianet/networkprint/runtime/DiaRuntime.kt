package com.dianet.networkprint.runtime

import android.app.Application
import com.dianet.core.db.CoreRepository
import com.dianet.core.mikrotik.RouterExtrasApi
import com.dianet.core.mikrotik.RouterOsAmbiguousWriteException
import com.dianet.core.mikrotik.RouterOsClient
import com.dianet.core.mikrotik.RouterOsConnectionException
import com.dianet.core.mikrotik.RouterOsTrapException
import com.dianet.core.mikrotik.RouterResource
import com.dianet.core.mikrotik.UmApi
import com.dianet.core.mikrotik.UmProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class RouterSession(
    val client: RouterOsClient,
    val host: String,
    val port: Int,
    val user: String
) {
    val um = UmApi(client)
    val extras = RouterExtrasApi(client)
    @Volatile var resource: RouterResource? = null
    @Volatile var customer: String = "admin"
    @Volatile var clockOffsetMs: Long = 0L
    @Volatile var umAvailable: Boolean = false
}

/** Application-wide singleton: lives as long as the process, independent of screen rotation / navigation. */
class DiaRuntime(val app: Application) {
    val repo = CoreRepository(app)

    /** Long operations run here, NOT in a screen scope, so leaving a screen never cancels a half-done batch. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _session = MutableStateFlow<RouterSession?>(null)
    val session: StateFlow<RouterSession?> = _session

    private val _profiles = MutableStateFlow<List<UmProfile>>(emptyList())
    val profiles: StateFlow<List<UmProfile>> = _profiles

    val batchRunner = BatchJobRunner(this)
    val removalRunner = RemovalJobRunner(this)

    /** Cards handed to the print screen when they do not belong to a stored batch (manual selection). */
    @Volatile var adhocPrintCards: List<Pair<String, String>> = emptyList()
    @Volatile var adhocPrintProfile: String = ""

    val connected: Boolean get() = _session.value != null

    suspend fun connect(host: String, port: Int, user: String, pass: String): RouterSession = withContext(Dispatchers.IO) {
        _session.value?.client?.close()
        val client = RouterOsClient(host, port, user, pass, useTls = (port == 8729))
        client.connectAndLogin()
        val s = RouterSession(client, host, port, user)
        s.resource = try { s.um.resource() } catch (e: Exception) { null }
        s.umAvailable = try { s.um.userManagerPresent() } catch (e: Exception) { false }
        if (s.umAvailable) {
            s.customer = try { s.um.defaultCustomer() } catch (e: Exception) { "admin" }
            s.clockOffsetMs = try { s.um.clockOffsetMillis() } catch (e: Exception) { 0L }
            _profiles.value = try { s.um.profiles() } catch (e: Exception) { emptyList() }
        } else {
            _profiles.value = emptyList()
        }
        _session.value = s
        s
    }

    suspend fun refreshProfiles() {
        val s = _session.value ?: return
        _profiles.value = withContext(Dispatchers.IO) { s.um.profiles() }
    }

    fun disconnect() {
        _session.value?.client?.close()
        _session.value = null
        _profiles.value = emptyList()
    }

    /** Runs a blocking router call on the IO dispatcher with the current session. */
    suspend fun <T> router(block: (RouterSession) -> T): T = withContext(Dispatchers.IO) {
        val s = _session.value ?: throw IllegalStateException("غير متصل بالراوتر")
        block(s)
    }
}

/** Human readable (Arabic) description of an exception. */
fun Throwable.friendly(): String = when (this) {
    is RouterOsTrapException -> "رفض الراوتر الأمر: $trapMessage"
    is RouterOsAmbiguousWriteException -> "انقطع الاتصال أثناء تنفيذ أمر كتابة، ونتيجته غير مؤكدة. تحقق من الراوتر قبل التكرار. ($message)"
    is RouterOsConnectionException -> "تعذر الاتصال بالراوتر أو انقطع الاتصال: $message"
    is kotlinx.coroutines.CancellationException -> "أُلغيت العملية"
    else -> message ?: javaClass.simpleName
}

/** Used by UI helpers (keeps the extension out of the global namespace). */
fun Throwable.friendlyMessage(): String = friendly()
