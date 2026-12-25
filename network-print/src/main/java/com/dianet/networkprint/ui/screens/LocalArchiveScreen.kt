package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.Money
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.runtime.NewCard
import com.dianet.networkprint.runtime.RemovalTask
import com.dianet.networkprint.runtime.createBatchRecord
import com.dianet.networkprint.ui.common.*
import java.io.File

/** One archived card (expired or deleted) in a common shape for display and actions. */
private class ArchItem(
    val key: String, val id: Long, val expiredTable: Boolean, val username: String, val password: String,
    val profile: String, val label: String, val remainingBytes: Long, val remainingUptimeSec: Long,
    val limitBytes: Long, val limitUptimeSec: Long, val validitySec: Long,
    val removalStatus: String, val disposition: String, val restored: Boolean, val kind: String, val at: Long
)

@Composable
fun LocalArchiveScreen(rt: DiaRuntime, onBack: () -> Unit, onOpenBatch: (Long) -> Unit, onPrint: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val batches by rt.repo.observeBatches().collectAsState(initial = emptyList())
    val prints by rt.repo.observePrintJobs().collectAsState(initial = emptyList())
    val expired by rt.repo.observeExpired().collectAsState(initial = emptyList())
    val deleted by rt.repo.observeDeleted().collectAsState(initial = emptyList())
    val daily by rt.repo.observeDaily().collectAsState(initial = emptyList())
    val log by rt.repo.observeLog().collectAsState(initial = emptyList())
    val removal by rt.removalRunner.state.collectAsState()
    val adding by rt.batchRunner.state.collectAsState()

    val tabs = listOf("الدفعات", "الطباعات", "المنتهية", "المحذوفة", "المبيعات اليومية", "السجل")
    var tab by remember { mutableStateOf(tabs[0]) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var restoreDialog by remember { mutableStateOf(false) }
    var restoreMode by remember { mutableStateOf("برصيدها المتبقي") }
    var retryDialog by remember { mutableStateOf(false) }
    val busy = removal.running || adding.running

    val archItems: List<ArchItem> = when (tab) {
        "المنتهية" -> expired.map {
            ArchItem("E${it.id}", it.id, true, it.username, it.password, it.profileName, expiredCategoryAr(it.category), it.remainingBytes,
                it.remainingUptimeSec, it.limitBytes, it.uptimeLimitSec, it.validitySec, it.removalStatus, it.disposition, it.restoredAt != null, it.kind, it.archivedAt)
        }
        "المحذوفة" -> deleted.map {
            ArchItem("D${it.id}", it.id, false, it.username, it.password, it.profileName, it.reason, it.remainingBytes,
                it.remainingUptimeSec, it.limitBytes, it.uptimeLimitSec, it.validitySec, it.removalStatus, it.disposition, it.restoredAt != null, it.kind, it.deletedAt)
        }
        else -> emptyList()
    }

    ScreenFrame("الأرشيف والدفعات", onBack) {
        ChipRow(tabs, tab) { tab = it; selected = emptySet() }
        OpProgressCard(removal, onCancel = { rt.removalRunner.cancel() }, onDismiss = { rt.removalRunner.acknowledge() })
        OpProgressCard(adding, onCancel = { rt.batchRunner.cancel() }, onDismiss = { rt.batchRunner.acknowledge() })
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        if (info.isNotEmpty()) Banner(info, Tone.OK)

        when (tab) {
            "الدفعات" -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(batches, key = { it.id }) { b ->
                    SectionCard(Modifier.clickable { onOpenBatch(b.id) }) {
                        Text("${b.profileName}  •  ${b.kind}", fontWeight = FontWeight.ExtraBold)
                        Text("${b.addedCount}/${b.requestedCount} مضاف • ${batchStatusAr(b.status)} • ${formatDateTime(b.createdAt)}", fontSize = 12.sp)
                        Text("السعر ${Money.format(b.priceCents)} • نقطة البيع ${b.posName ?: "-"} • المحاسبة: ${accountingStatusAr(b.accountingStatus)}", fontSize = 12.sp)
                        if (b.addedCount > 0) SecondaryButton("طباعة المضاف", Modifier.fillMaxWidth()) { onPrint(b.id) }
                    }
                }
            }
            "الطباعات" -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(prints, key = { it.id }) { p ->
                    SectionCard {
                        Text(p.pdfFileName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${p.cardCount} كرت • ${formatDateTime(p.printedAt)} • ${p.templateName}", fontSize = 12.sp)
                        val f = File(p.pdfPath)
                        if (f.exists()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton("فتح", Modifier.weight(1f)) { openPdf(ctx, f, false) }
                            SecondaryButton("مشاركة", Modifier.weight(1f)) { openPdf(ctx, f, true) }
                            if (p.batchId != null) SecondaryButton("إعادة طباعة", Modifier.weight(1f)) { onPrint(p.batchId!!) }
                        } else Text("الملف غير موجود على الجهاز.", fontSize = 12.sp)
                    }
                }
            }
            "المنتهية", "المحذوفة" -> {
                val pendingCount = archItems.count { it.removalStatus == DiaCoreContract.REMOVAL_PENDING }
                if (pendingCount > 0) Banner("$pendingCount كرت مؤرشف لم يُحذف من الراوتر بعد. حدّدها واضغط «إعادة محاولة الحذف».", Tone.WARN)
                SectionCard {
                    Text("${archItems.size} كرت • المحدد ${selected.size}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("تحديد الكل", Modifier.weight(1f)) { selected = archItems.map { it.key }.toSet() }
                        SecondaryButton("إلغاء", Modifier.weight(1f)) { selected = emptySet() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("استعادة للراوتر", Modifier.weight(1f), enabled = selected.isNotEmpty() && session?.umAvailable == true && !busy) { restoreDialog = true }
                        SecondaryButton("إعادة محاولة الحذف", Modifier.weight(1f), enabled = selected.isNotEmpty() && session != null && !busy) { retryDialog = true }
                    }
                    SecondaryButton("طباعة المحدد", Modifier.fillMaxWidth(), enabled = selected.isNotEmpty()) {
                        rt.adhocPrintCards = archItems.filter { it.key in selected }.map { it.username to it.password }
                        onPrint(-1)
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(archItems, key = { a -> a.key }) { it ->
                        Row(Modifier.fillMaxWidth().clickable { selected = if (it.key in selected) selected - it.key else selected + it.key }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(it.key in selected, { c -> selected = if (c) selected + it.key else selected - it.key })
                            Column(Modifier.weight(1f)) {
                                Text(it.username, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text("${it.profile.ifBlank { "-" }} • ${it.label} • متبقي ${if (it.limitBytes > 0) formatBytes(it.remainingBytes) else "مفتوح"}" +
                                    (if (it.limitUptimeSec > 0) " / ${formatDurationAr(it.remainingUptimeSec)}" else "") , fontSize = 11.sp)
                                Text("${formatDateTime(it.at)} • ${dispositionAr(it.disposition)}" +
                                    (if (it.removalStatus == DiaCoreContract.REMOVAL_PENDING) " • لم يُحذف من الراوتر" else "") +
                                    (if (it.removalStatus == DiaCoreContract.REMOVAL_SKIPPED) " • تُخطّي (تغيّرت حالته)" else "") +
                                    (if (it.restored) " • استُعيد" else ""), fontSize = 11.sp)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            "المبيعات اليومية" -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(daily, key = { it.id }) { d ->
                    SectionCard {
                        Text(d.dateKey, fontWeight = FontWeight.ExtraBold)
                        Text("${d.uniqueCardsCount} كرت • ${Money.format(d.totalRevenueCents)} • ↓${formatBytes(d.totalDownloadBytes)} ↑${formatBytes(d.totalUploadBytes)}", fontSize = 12.sp)
                    }
                }
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(log, key = { it.id }) { l ->
                    Text("${formatDateTime(l.createdAt)} • ${l.summary}", fontSize = 12.sp)
                    HorizontalDivider()
                }
            }
        }
    }

    if (restoreDialog) {
        val sel = archItems.filter { it.key in selected }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { restoreDialog = false },
            title = { Text("استعادة ${sel.size} كرت إلى الراوتر", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تُنشأ دفعة استعادة جديدة وتُضاف الكروت بنفس طريقة الإضافة (بلا تكرار) ثم يمكنك طباعتها.", fontSize = 13.sp)
                    ChipRow(listOf("برصيدها المتبقي", "باقة كاملة جديدة"), restoreMode) { restoreMode = it }
                    Text(
                        if (restoreMode == "برصيدها المتبقي")
                            "تُفعَّل باقة خاصة بالحجم/الوقت المتبقي بسعر 0 (لا تُحتسب مبيعاً جديداً). الصلاحية تبدأ من أول دخول. الكرت الذي انتهى رصيده لا يُستعاد بهذا الوضع."
                        else "تُفعَّل الباقة الأصلية بكامل رصيدها. قد يعني خسارة مالية إن كان الكرت قد استُهلك.",
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    restoreDialog = false
                    if (busy) return@TextButton
                    scope.launchSafe({ error = it }) {
                        rt.refreshProfiles()
                        val prof = rt.profiles.value.associateBy { p -> p.name }
                        val skipped = ArrayList<String>()
                        val um = ArrayList<NewCard>()
                        val hs = ArrayList<NewCard>()
                        val cache = HashMap<String, String>()
                        for (item in sel) {
                            if (item.removalStatus != DiaCoreContract.REMOVAL_DONE) { skipped.add("${item.username}: لم يُحذف من الراوتر بعد"); continue }
                            if (item.restored) { skipped.add("${item.username}: استُعيد سابقاً"); continue }
                            if (item.kind == DiaCoreContract.KIND_HOTSPOT) { hs.add(NewCard(item.username, item.password, item.profile)); continue }
                            val base = prof[item.profile]
                            if (base == null) { skipped.add("${item.username}: الباقة «${item.profile}» غير موجودة"); continue }
                            val unlimited = base.transferLimitBytes <= 0 && base.uptimeLimitSec <= 0
                            if (restoreMode != "برصيدها المتبقي" || unlimited) { um.add(NewCard(item.username, item.password, base.name)); continue }
                            val dataDone = base.transferLimitBytes > 0 && item.remainingBytes <= 0
                            val timeDone = base.uptimeLimitSec > 0 && item.remainingUptimeSec <= 0
                            if (dataDone || timeDone) { skipped.add("${item.username}: انتهى رصيده (اختر «باقة كاملة جديدة» إن أردت)"); continue }
                            val key = "${base.name}|${item.remainingBytes / (1024 * 1024)}|${item.remainingUptimeSec / 60}"
                            var pn = cache[key]
                            if (pn == null) {
                                pn = rt.router { r -> r.um.ensureRemainderProfile(r.customer, base, item.remainingBytes, item.remainingUptimeSec, base.validitySec) }
                                cache[key] = pn
                            }
                            um.add(NewCard(item.username, item.password, pn))
                        }
                        var started = ""
                        if (um.isNotEmpty()) {
                            val id = rt.createBatchRecord(DiaCoreContract.KIND_RESTORE, um.first().profileOverride, 0L, um, prefix = "RESTORE")
                            started = if (rt.batchRunner.start(id)) "بدأت استعادة ${um.size} كرت." else "أُنشئت دفعة الاستعادة #$id؛ افتحها من «الدفعات» وأكملها."
                        }
                        if (hs.isNotEmpty()) {
                            val hid = rt.createBatchRecord(DiaCoreContract.KIND_HOTSPOT, hs.first().profileOverride, 0L, hs, prefix = "RESTORE")
                            started += " أُنشئت دفعة استعادة هوتسبوت #$hid (افتحها من «الدفعات» لإكمالها)."
                        }
                        info = started
                        if (skipped.isNotEmpty()) error = "لم تُستعد ${skipped.size}:\n" + skipped.take(8).joinToString("\n")
                        selected = emptySet()
                    }
                }) { Text("استعد", fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { restoreDialog = false }) { Text("إلغاء") } }
        )
    }
    if (retryDialog) {
        ConfirmDialog("إعادة محاولة الحذف", "ستُحذف من الراوتر الكروت المحددة التي ما زالت «بانتظار الحذف» فقط.", "ابدأ", danger = true,
            onConfirm = {
                retryDialog = false
                val tasks = archItems.filter { it.key in selected && it.removalStatus == DiaCoreContract.REMOVAL_PENDING }
                    .map { RemovalTask(it.expiredTable, it.id, it.username, it.kind) }
                if (tasks.isEmpty()) info = "لا توجد كروت بانتظار الحذف في التحديد."
                else if (!rt.removalRunner.start("إعادة محاولة الحذف", tasks)) error = "عملية أخرى جارية."
                selected = emptySet()
            }, onDismiss = { retryDialog = false })
    }
}
