package com.dianet.networkprint.runtime

import com.dianet.core.db.DiaCoreContract
import com.dianet.core.mikrotik.BatchSpec
import com.dianet.core.mikrotik.BatchStore
import com.dianet.core.mikrotik.CardBatchProcessor
import com.dianet.core.mikrotik.CardRec
import com.dianet.core.mikrotik.MikroTikV6SessionService
import com.dianet.core.mikrotik.RouterOsAmbiguousWriteException
import com.dianet.core.mikrotik.RouterOsConnectionException
import com.dianet.core.mikrotik.RouterOsException
import com.dianet.core.mikrotik.RouterOsTrapException
import com.dianet.core.mikrotik.UmUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

data class OpState(
    val title: String = "",
    val running: Boolean = false,
    val finished: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String = "",
    val error: String = "",
    val batchId: Long? = null,
    val added: Int = 0,
    val failed: Int = 0
)

/** Adds / completes / restores the cards of a stored batch. Survives screen changes (runs in the app scope). */
class BatchJobRunner(private val rt: DiaRuntime) {
    private val _state = MutableStateFlow(OpState())
    val state: StateFlow<OpState> = _state
    @Volatile private var cancelRequested = false
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    fun cancel() { cancelRequested = true }

    fun acknowledge() { if (!isRunning) _state.value = OpState() }

    /** @return false if another operation is still running. */
    fun start(batchId: Long): Boolean {
        if (isRunning || rt.removalRunner.isRunning) return false
        cancelRequested = false
        _state.value = OpState(title = "إضافة الكروت إلى الراوتر", running = true, batchId = batchId, message = "جارٍ التحضير…")
        MikroTikV6SessionService.start(rt.app, "إضافة كروت إلى الراوتر…")
        job = rt.scope.launch(Dispatchers.IO) {
            try {
                execute(batchId)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(running = false, finished = true, error = e.friendly())
                try { rt.repo.recomputeBatch(batchId) } catch (_: Throwable) {}
            } finally {
                MikroTikV6SessionService.stop(rt.app)
            }
        }
        return true
    }

    private suspend fun execute(batchId: Long) {
        val repo = rt.repo
        val s = rt.session.value ?: throw IllegalStateException("غير متصل بالراوتر")
        val b = repo.batch(batchId) ?: throw IllegalStateException("الدفعة غير موجودة")
        repo.setBatchStatus(batchId, DiaCoreContract.BATCH_ADDING)

        val spec = BatchSpec(
            batchUid = b.batchUid, kind = b.kind, profile = b.profileName, customer = b.customer.ifBlank { s.customer },
            sharedUsers = b.sharedUsers, bindMac = b.bindMac, hotspotServer = b.hotspotServer,
            limitUptimeSec = b.limitUptimeSec, limitBytes = b.limitBytes
        )
        val store = object : BatchStore {
            override fun loadCards(): List<CardRec> = runBlocking {
                repo.cards(batchId).map { CardRec(it.id, it.username, it.password, it.status, it.profileOverride) }
            }
            override fun mark(cardId: Long, status: String, error: String, routerId: String) {
                runBlocking { repo.markCard(cardId, status, error, routerId) }
            }
        }
        var lastNotify = 0
        val processor = CardBatchProcessor(
            um = s.um, extras = s.extras, spec = spec, store = store,
            isCancelled = { cancelRequested },
            onProgress = { done, total, added, failed, msg ->
                _state.value = _state.value.copy(done = done, total = total, added = added, failed = failed, message = msg)
                if (done - lastNotify >= 10) {
                    lastNotify = done
                    MikroTikV6SessionService.update(rt.app, "إضافة الكروت: $done / $total")
                }
            },
            pauseMs = 15L
        )
        val summary = processor.run()
        val nb = repo.recomputeBatch(batchId)

        if (b.kind == DiaCoreContract.KIND_RESTORE || b.prefix == "RESTORE") {
            val ok = repo.cards(batchId).filter { it.status == DiaCoreContract.CARD_ADDED }.map { it.username }
            if (ok.isNotEmpty()) repo.markArchivesRestoredByNames(ok)
        }
        repo.log(
            "BATCH_RUN",
            "دفعة ${b.profileName}: أُضيف ${nb?.addedCount ?: summary.added} من ${b.requestedCount}",
            summary.stopReason
        )
        val msg = buildString {
            append("تمت إضافة ${nb?.addedCount ?: summary.added} من ${b.requestedCount} كرت.")
            if (summary.unverified > 0) append(" ${summary.unverified} كرت غير مؤكد التفعيل (افحصها من تفاصيل الدفعة).")
        }
        _state.value = OpState(
            title = "إضافة الكروت", running = false, finished = true, batchId = batchId,
            done = _state.value.done, total = _state.value.total, added = nb?.addedCount ?: summary.added,
            failed = nb?.failedCount ?: summary.failed, message = msg, error = summary.stopReason
        )
    }
}

class RemovalTask(
    val expiredTable: Boolean,
    val archiveId: Long,
    val username: String,
    val kind: String,
    /** Re-checked against FRESH router data right before deleting; false => skipped (e.g. the card was renewed). */
    val stillEligible: ((UmUser) -> Boolean)? = null
)

/**
 * Removes cards from the router AFTER they were archived (write-ahead). Each task is verified against the router:
 * the archive row is only marked REMOVED when the card is really gone.
 */
class RemovalJobRunner(private val rt: DiaRuntime) {
    private val _state = MutableStateFlow(OpState())
    val state: StateFlow<OpState> = _state
    @Volatile private var cancelRequested = false
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true
    fun cancel() { cancelRequested = true }
    fun acknowledge() { if (!isRunning) _state.value = OpState() }

    fun start(title: String, tasks: List<RemovalTask>): Boolean {
        if (isRunning || rt.batchRunner.isRunning) return false
        cancelRequested = false
        _state.value = OpState(title = title, running = true, total = tasks.size, message = "جارٍ الحذف من الراوتر…")
        MikroTikV6SessionService.start(rt.app, "$title…")
        job = rt.scope.launch(Dispatchers.IO) {
            try {
                execute(title, tasks)
            } catch (e: Throwable) {
                _state.value = _state.value.copy(running = false, finished = true, error = e.friendly())
            } finally {
                MikroTikV6SessionService.stop(rt.app)
            }
        }
        return true
    }

    private suspend fun setRemoval(t: RemovalTask, status: String) {
        if (t.expiredTable) rt.repo.setExpiredRemoval(t.archiveId, status) else rt.repo.setDeletedRemoval(t.archiveId, status)
    }

    private suspend fun execute(title: String, tasks: List<RemovalTask>) {
        val s = rt.session.value ?: throw IllegalStateException("غير متصل بالراوتر")
        var removed = 0
        var skipped = 0
        var pending = 0
        var stopReason = ""
        var done = 0
        for (t in tasks) {
            if (cancelRequested) { stopReason = "أوقفتَ العملية"; break }
            try {
                if (t.kind == DiaCoreContract.KIND_HOTSPOT) {
                    val f = s.extras.hotspotFind(t.username)
                    if (f == null) { setRemoval(t, DiaCoreContract.REMOVAL_DONE); removed++ }
                    else {
                        try { s.extras.hotspotUserRemove(f.first) } catch (e: RouterOsAmbiguousWriteException) { /* verified below */ }
                        if (s.extras.hotspotFind(t.username) == null) { setRemoval(t, DiaCoreContract.REMOVAL_DONE); removed++ } else pending++
                    }
                } else {
                    val u = s.um.findUser(t.username)
                    if (u == null) {
                        setRemoval(t, DiaCoreContract.REMOVAL_DONE); removed++
                    } else if (t.stillEligible != null && !t.stillEligible.invoke(u)) {
                        setRemoval(t, DiaCoreContract.REMOVAL_SKIPPED); skipped++
                    } else {
                        try { s.um.removeUser(u.id) } catch (e: RouterOsAmbiguousWriteException) { /* verified below */ }
                        if (s.um.findUser(t.username) == null) { setRemoval(t, DiaCoreContract.REMOVAL_DONE); removed++ } else pending++
                    }
                }
            } catch (e: RouterOsTrapException) {
                pending++
            } catch (e: RouterOsConnectionException) {
                stopReason = "انقطع الاتصال بالراوتر: ${e.message}"; pending++
            } catch (e: RouterOsException) {
                stopReason = e.message ?: "خطأ"; pending++
            }
            done++
            _state.value = _state.value.copy(done = done, added = removed, failed = pending, message = "حُذف $removed • تُرك $pending")
            if (stopReason.isNotEmpty()) break
        }
        pending += (tasks.size - done)
        rt.repo.log("REMOVAL", "$title: حُذف $removed، تخطّي $skipped، بقي $pending", stopReason)
        _state.value = OpState(
            title = title, running = false, finished = true, done = done, total = tasks.size, added = removed, failed = pending,
            message = "حُذف $removed كرت من الراوتر" + (if (skipped > 0) "، وتم تخطي $skipped (تغيّرت حالتها)" else "") +
                (if (pending > 0) "، وبقي $pending بحاجة لإعادة المحاولة من الأرشيف" else ""),
            error = stopReason
        )
    }
}
