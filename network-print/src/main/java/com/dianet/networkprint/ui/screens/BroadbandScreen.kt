package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.BroadbandAutomationConfigEntity
import com.dianet.core.db.CardBatchEntity
import com.dianet.core.db.CardSaleEntity
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.Money
import com.dianet.core.db.SecretBox
import com.dianet.core.mikrotik.RouterOsAmbiguousWriteException
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.runtime.NewCard
import com.dianet.networkprint.runtime.createBatchRecord
import com.dianet.networkprint.ui.common.*

@Composable
fun BroadbandScreen(rt: DiaRuntime, onBack: () -> Unit, onPrint: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val profiles by rt.profiles.collectAsState()
    val batches by rt.repo.observeBatches().collectAsState(initial = emptyList())
    val op by rt.batchRunner.state.collectAsState()
    val tabs = listOf("إضافة مشترك", "المشتركون", "المتصلون الآن", "الأتمتة")
    var tab by remember { mutableStateOf(tabs[0]) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }

    var profile by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var subscriber by remember { mutableStateOf("") }
    var confirmAdd by remember { mutableStateOf(false) }
    var renew by remember { mutableStateOf<CardBatchEntity?>(null) }
    var ppp by remember { mutableStateOf<List<Map<String, String>>?>(null) }
    var loading by remember { mutableStateOf(false) }

    var cfg by remember { mutableStateOf(BroadbandAutomationConfigEntity()) }
    var tokenPlain by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        rt.repo.broadbandOnce()?.let { cfg = it; tokenPlain = SecretBox.decrypt(it.telegramBotTokenEnc) }
    }
    val subs = batches.filter { it.kind == DiaCoreContract.KIND_BROADBAND }

    ScreenFrame("برودباند (PPPoE عبر User Manager)", onBack) {
        if (session?.umAvailable != true) { Banner("تحتاج اتصالاً بالراوتر (User Manager).", Tone.ERROR); return@ScreenFrame }
        ChipRow(tabs, tab) { tab = it }
        OpProgressCard(op, onCancel = { rt.batchRunner.cancel() }, onDismiss = { rt.batchRunner.acknowledge() })
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        if (info.isNotEmpty()) Banner(info, Tone.OK)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) {
                "إضافة مشترك" -> SectionCard {
                    Text("ينشئ مستخدماً في User Manager ويفعّل له الباقة (يصادق عليه خادم PPPoE عبر RADIUS).", fontSize = 12.sp)
                    DropdownField("الباقة", profiles.map { it.name }, profile, { profile = it }, Modifier.fillMaxWidth())
                    Field(username, { username = it.trim() }, "اسم المستخدم", Modifier.fillMaxWidth())
                    Field(password, { password = it.trim() }, "كلمة المرور", Modifier.fillMaxWidth())
                    Field(subscriber, { subscriber = it }, "اسم المشترك / ملاحظة", Modifier.fillMaxWidth())
                    PrimaryButton("إضافة المشترك", Modifier.fillMaxWidth(), enabled = !op.running) {
                        when {
                            profile.isBlank() -> error = "اختر الباقة"
                            username.length < 3 -> error = "اسم المستخدم 3 أحرف على الأقل"
                            password.length < 3 -> error = "كلمة المرور 3 أحرف على الأقل"
                            else -> { error = ""; confirmAdd = true }
                        }
                    }
                }
                "المشتركون" -> {
                    Text("${subs.size} مشترك مسجل", fontWeight = FontWeight.ExtraBold)
                    subs.forEach { b ->
                        SectionCard {
                            Text("${b.posName ?: "-"} • ${b.profileName}", fontWeight = FontWeight.Bold)
                            Text("${batchStatusAr(b.status)} • ${formatDateTime(b.createdAt)}", fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SecondaryButton("تجديد الاشتراك", Modifier.weight(1f), enabled = b.status == DiaCoreContract.BATCH_COMPLETE && !op.running) { renew = b }
                                if (b.addedCount > 0) SecondaryButton("طباعة", Modifier.weight(1f)) { onPrint(b.id) }
                            }
                        }
                    }
                }
                "المتصلون الآن" -> SectionCard {
                    PrimaryButton(if (loading) "جارٍ الجلب…" else "إظهار المتصلين (PPP)", Modifier.fillMaxWidth(), enabled = !loading) {
                        loading = true; error = ""
                        scope.launchSafe({ error = it; loading = false }) { ppp = rt.router { it.extras.pppActive() }; loading = false }
                    }
                    ppp?.let { list ->
                        Text("${list.size} اتصال", fontWeight = FontWeight.ExtraBold)
                        list.forEach { Text("${it["name"]} • ${it["address"]} • ${it["caller-id"]} • ${it["uptime"]}", fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
                    }
                }
                else -> SectionCard {
                    Text("إعدادات الأتمتة (محفوظة فقط في هذه النسخة، التنفيذ الآلي قيد التطوير).", fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(cfg.autoRenewEnabled, { cfg = cfg.copy(autoRenewEnabled = it) }); Text("  تجديد تلقائي") }
                    Field(tokenPlain, { tokenPlain = it.trim() }, "Telegram Bot Token (يُحفظ مشفّراً)", Modifier.fillMaxWidth())
                    Field(cfg.telegramChatId, { cfg = cfg.copy(telegramChatId = it.trim()) }, "Telegram Chat ID", Modifier.fillMaxWidth())
                    Field(cfg.paymentWebhookUrl, { cfg = cfg.copy(paymentWebhookUrl = it.trim()) }, "رابط Webhook للدفع", Modifier.fillMaxWidth())
                    PrimaryButton("حفظ", Modifier.fillMaxWidth()) {
                        scope.launchSafe({ error = it }) {
                            rt.repo.saveBroadband(cfg.copy(id = 1, telegramBotTokenEnc = SecretBox.encrypt(tokenPlain), updatedAt = System.currentTimeMillis()))
                            info = "حُفظت الإعدادات"
                        }
                    }
                }
            }
        }
    }

    if (confirmAdd) {
        ConfirmDialog("إضافة مشترك", "سيُنشأ المستخدم «$username» وتُفعَّل له الباقة «$profile».", "إضافة",
            onConfirm = {
                confirmAdd = false
                scope.launchSafe({ error = it }) {
                    val prof = profiles.firstOrNull { it.name == profile } ?: throw IllegalStateException("الباقة غير موجودة")
                    val exists = rt.router { it.um.findUser(username) } != null || username.lowercase() in rt.repo.allKnownUsernames()
                    if (exists) { error = "اسم المستخدم موجود مسبقاً (في الراوتر أو الأرشيف)"; return@launchSafe }
                    val id = rt.createBatchRecord(DiaCoreContract.KIND_BROADBAND, prof.name, Money.toCents(prof.price), listOf(NewCard(username, password)),
                        posName = subscriber.ifBlank { null })
                    if (rt.batchRunner.start(id)) { username = ""; password = ""; subscriber = ""; info = "بدأت الإضافة." }
                    else error = "عملية أخرى جارية. افتح المشترك من «الأرشيف والدفعات» وأكمله."
                }
            }, onDismiss = { confirmAdd = false })
    }
    renew?.let { b ->
        ConfirmDialog("تجديد الاشتراك", "سيُفعَّل للمشترك باقة «${b.profileName}» مرة أخرى ويُسجَّل البيع. إن انقطع الاتصال أثناء الأمر فتحقق من الراوتر قبل التكرار.", "جدّد",
            onConfirm = {
                renew = null
                scope.launchSafe({ error = it }) {
                    val card = rt.repo.cards(b.id).firstOrNull { it.status == DiaCoreContract.CARD_ADDED } ?: throw IllegalStateException("لا يوجد كرت مضاف")
                    val prof = rt.profiles.value.firstOrNull { it.name == b.profileName }
                    try {
                        rt.router { it.um.activateProfile(b.customer, card.username, b.profileName) }
                    } catch (e: RouterOsAmbiguousWriteException) {
                        rt.repo.log("RENEW_UNVERIFIED", "تجديد غير مؤكد ${card.username}", e.message.orEmpty())
                        throw e
                    }
                    val cents = prof?.let { Money.toCents(it.price) } ?: b.priceCents
                    rt.repo.recordSales(listOf(CardSaleEntity(
                        username = card.username, batchId = b.id, profileName = b.profileName, priceCents = cents, priceSource = "RENEWAL",
                        posName = b.posName, firstUseAt = System.currentTimeMillis(), downloadBytes = 0, uploadBytes = 0, port = "renewal"
                    )))
                    rt.repo.log("RENEW", "تجديد ${card.username}", b.profileName)
                    info = "جُدّد اشتراك ${card.username}"
                }
            }, onDismiss = { renew = null })
    }
}
