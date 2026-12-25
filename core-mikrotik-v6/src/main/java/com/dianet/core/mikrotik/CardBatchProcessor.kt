package com.dianet.core.mikrotik

/** Card states. The strings MUST stay identical to DiaCoreContract.CARD_* in core-database. */
object CardState {
    const val PENDING = "PENDING"
    const val USER_ADDED = "USER_ADDED"
    const val ACTIVATING = "ACTIVATING"
    const val ADDED = "ADDED"
    const val FAILED = "FAILED"
    const val UNVERIFIED = "UNVERIFIED"
}

data class BatchSpec(
    val batchUid: String,
    /** "UM", "RESTORE", "BROADBAND" (User Manager flow) or "HOTSPOT". */
    val kind: String,
    val profile: String,
    val customer: String,
    val sharedUsers: Int,
    val bindMac: Boolean,
    val hotspotServer: String = "",
    val limitUptimeSec: Long = 0,
    val limitBytes: Long = 0,
    val commentPrefix: String = "DIAMS:"
)

data class CardRec(val id: Long, val username: String, val password: String, val status: String, val profileOverride: String = "")

interface BatchStore {
    fun loadCards(): List<CardRec>
    /** Must persist immediately. Throwing here aborts the run (nothing may happen on the router that is not recorded). */
    fun mark(cardId: Long, status: String, error: String, routerId: String)
}

data class RunSummary(val added: Int, val failed: Int, val unverified: Int, val stopped: Boolean, val stopReason: String)

/**
 * Adds the cards of one batch to the router, one by one, with these guarantees:
 *  1. A card is NEVER created twice: before every (re)creation the router is asked whether it already exists.
 *  2. A profile is NEVER activated twice automatically: ACTIVATING is persisted BEFORE the activation command and
 *     an unclear outcome becomes UNVERIFIED (a person decides), unless the router already shows an active profile.
 *  3. Every card result is persisted immediately through [BatchStore.mark].
 *  4. Ownership of an existing router user is proven by the comment marker "DIAMS:<batchUid>".
 * BLOCKING: run on a background thread.
 */
class CardBatchProcessor(
    private val um: UmApi,
    private val extras: RouterExtrasApi,
    private val spec: BatchSpec,
    private val store: BatchStore,
    private val isCancelled: () -> Boolean,
    private val onProgress: (done: Int, total: Int, added: Int, failed: Int, message: String) -> Unit,
    private val pauseMs: Long = 15L
) {
    private val marker = spec.commentPrefix + spec.batchUid
    private var added = 0
    private var failed = 0
    private var unverified = 0
    private var stopReason = ""

    private val isHotspot get() = spec.kind == "HOTSPOT"

    fun run(): RunSummary {
        val all = try { store.loadCards() } catch (e: Exception) { return RunSummary(0, 0, 0, true, "تعذر قراءة الكروت: ${e.message}") }
        added = all.count { it.status == CardState.ADDED }
        val todo = all.filter { it.status == CardState.PENDING || it.status == CardState.USER_ADDED || it.status == CardState.ACTIVATING || it.status == CardState.FAILED }
        val total = todo.size
        var done = 0
        try {
            val brief = if (isHotspot) null else um.briefUsers()
            for (card in todo) {
                if (isCancelled()) { stopReason = "أوقفتَ العملية"; break }
                val go = try {
                    if (isHotspot) processHotspot(card) else processUm(card, brief!!)
                } catch (e: RouterOsConnectionException) {
                    stopReason = "انقطع الاتصال بالراوتر: ${e.message}"; false
                } catch (e: RouterOsAmbiguousWriteException) {
                    stopReason = "نتيجة آخر أمر غير مؤكدة (${e.message}). افحص الراوتر ثم أكمل الدفعة."; false
                } catch (e: RouterOsTrapException) {
                    stopReason = "رفض الراوتر الأمر: ${e.trapMessage}"; false
                }
                done++
                onProgress(done, total, added, failed, "$added مضافة • $failed فاشلة")
                if (!go) break
                if (pauseMs > 0) Thread.sleep(pauseMs)
            }
        } catch (e: RouterOsException) {
            stopReason = "تعذر قراءة حالة الراوتر: ${e.message}"
        } catch (e: Exception) {
            stopReason = "خطأ: ${e.message}"
        }
        return RunSummary(added, failed, unverified, stopReason.isNotEmpty(), stopReason)
    }

    // ------------------------------------------------------------------ User Manager flow

    /** @return true to continue with the next card, false to stop the whole batch. */
    private fun processUm(card: CardRec, brief: HashMap<String, UmApi.UserBrief>): Boolean {
        val profile = card.profileOverride.ifBlank { spec.profile }
        val ex = brief[card.username.lowercase()]

        // ---- cards whose activation was already started in an earlier run
        if (card.status == CardState.ACTIVATING) {
            val u = ex ?: um.findUser(card.username)?.let { UmApi.UserBrief(it.id, it.comment, it.actualProfile) }
            return if (u != null && u.actualProfile.isNotBlank()) {
                store.mark(card.id, CardState.ADDED, "", u.id); added++; true
            } else {
                store.mark(card.id, CardState.UNVERIFIED, "لم يتأكد تفعيل الباقة (انقطاع أثناء التفعيل). افحص الكرت في الراوتر.", u?.id.orEmpty())
                unverified++; failed++; true
            }
        }

        var routerId = ""
        if (ex != null) {
            if (ex.comment != marker) {
                store.mark(card.id, CardState.FAILED, "الاسم موجود مسبقاً على الراوتر لكرت آخر", "")
                failed++; return true
            }
            routerId = ex.id
            if (ex.actualProfile.isNotBlank()) {          // already created AND activated earlier
                store.mark(card.id, CardState.ADDED, "", routerId); added++; return true
            }
            if (card.status != CardState.USER_ADDED) store.mark(card.id, CardState.USER_ADDED, "", routerId)
        } else {
            // ---- step 1: create the user (never sent twice without verification)
            val created = createUmUser(card)
            when (created) {
                is Created.Id -> { routerId = created.id; store.mark(card.id, CardState.USER_ADDED, "", routerId) }
                Created.Conflict -> { store.mark(card.id, CardState.FAILED, "الاسم موجود مسبقاً على الراوتر لكرت آخر", ""); failed++; return true }
                is Created.Stop -> { store.mark(card.id, CardState.PENDING, created.reason, ""); stopReason = created.reason; return false }
            }
        }

        // ---- step 2: activate the profile. ACTIVATING is recorded BEFORE sending the command.
        store.mark(card.id, CardState.ACTIVATING, "", routerId)
        try {
            um.activateProfile(spec.customer, card.username, profile)
        } catch (e: RouterOsTrapException) {
            // definite refusal: nothing was activated
            store.mark(card.id, CardState.USER_ADDED, "رفض التفعيل: ${e.trapMessage}", routerId)
            failed++; stopReason = "رفض الراوتر تفعيل الباقة «$profile»: ${e.trapMessage}"; return false
        } catch (e: RouterOsAmbiguousWriteException) {
            val u = try { um.findUser(card.username) } catch (x: RouterOsException) { null }
            if (u != null && u.actualProfile.isNotBlank()) {
                store.mark(card.id, CardState.ADDED, "", routerId); added++; return true
            }
            store.mark(card.id, CardState.UNVERIFIED, "انقطع الاتصال أثناء التفعيل ولم يتأكد الراوتر من النتيجة", routerId)
            unverified++; failed++; stopReason = "انقطع الاتصال أثناء تفعيل الكرت ${card.username}"; return false
        } catch (e: RouterOsConnectionException) {
            // failed before sending: safe
            store.mark(card.id, CardState.USER_ADDED, "تعذر الاتصال قبل التفعيل", routerId)
            stopReason = "انقطع الاتصال بالراوتر: ${e.message}"; return false
        }
        store.mark(card.id, CardState.ADDED, "", routerId); added++
        return true
    }

    private sealed class Created {
        class Id(val id: String) : Created()
        object Conflict : Created()
        class Stop(val reason: String) : Created()
    }

    private fun createUmUser(card: CardRec): Created {
        var attempt = 0
        while (true) {
            attempt++
            try {
                val id = um.addUser(spec.customer, card.username, card.password, spec.sharedUsers, spec.bindMac, marker)
                return Created.Id(id.orEmpty())
            } catch (e: RouterOsTrapException) {
                return if (e.trapMessage.contains("already have", true)) Created.Conflict
                else Created.Stop("رفض الراوتر إضافة المستخدم: ${e.trapMessage}")
            } catch (e: RouterOsConnectionException) {
                return Created.Stop("تعذر الاتصال بالراوتر قبل الإضافة: ${e.message}")
            } catch (e: RouterOsAmbiguousWriteException) {
                // verify before doing anything else
                val u = try { um.findUser(card.username) } catch (x: RouterOsException) {
                    return Created.Stop("انقطع الاتصال ولم يمكن التحقق من الكرت ${card.username}. أكمل الدفعة لاحقاً (سيتم التحقق أولاً).")
                }
                if (u != null) return if (u.comment == marker) Created.Id(u.id) else Created.Conflict
                if (attempt >= 2) return Created.Stop("انقطع الاتصال مرتين أثناء إضافة ${card.username}")
                // verified absent -> one more attempt is safe
            }
        }
    }

    // ------------------------------------------------------------------ Hotspot flow (single step)

    private fun processHotspot(card: CardRec): Boolean {
        val profile = card.profileOverride.ifBlank { spec.profile }
        val ex = extras.hotspotFind(card.username)
        if (ex != null) {
            return if (ex.second == marker) { store.mark(card.id, CardState.ADDED, "", ex.first); added++; true }
            else { store.mark(card.id, CardState.FAILED, "الاسم موجود مسبقاً على الراوتر", ""); failed++; true }
        }
        var attempt = 0
        while (true) {
            attempt++
            try {
                val id = extras.hotspotUserAdd(card.username, card.password, profile, spec.hotspotServer, spec.limitUptimeSec, spec.limitBytes, marker)
                store.mark(card.id, CardState.ADDED, "", id.orEmpty()); added++; return true
            } catch (e: RouterOsTrapException) {
                store.mark(card.id, CardState.FAILED, e.trapMessage, ""); failed++
                if (e.trapMessage.contains("already have", true)) return true
                stopReason = "رفض الراوتر: ${e.trapMessage}"; return false
            } catch (e: RouterOsConnectionException) {
                stopReason = "تعذر الاتصال بالراوتر: ${e.message}"; return false
            } catch (e: RouterOsAmbiguousWriteException) {
                val f = try { extras.hotspotFind(card.username) } catch (x: RouterOsException) {
                    stopReason = "انقطع الاتصال ولم يمكن التحقق من ${card.username}"; return false
                }
                if (f != null) {
                    if (f.second == marker) { store.mark(card.id, CardState.ADDED, "", f.first); added++; return true }
                    store.mark(card.id, CardState.FAILED, "الاسم موجود مسبقاً", ""); failed++; return true
                }
                if (attempt >= 2) { stopReason = "انقطع الاتصال مرتين أثناء إضافة ${card.username}"; return false }
            }
        }
    }
}
