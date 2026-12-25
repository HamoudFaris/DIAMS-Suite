package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.CardSaleEntity
import com.dianet.core.db.DailySalesArchiveEntity
import com.dianet.core.db.Money
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import org.json.JSONObject
import java.util.TimeZone

@Composable
fun UmSalesScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val today = remember { formatDay(System.currentTimeMillis()) }
    var fromText by remember { mutableStateOf(today) }
    var toText by remember { mutableStateOf(today) }
    var sales by remember { mutableStateOf<List<CardSaleEntity>>(emptyList()) }
    var shownRange by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    val from = parseDayStart(fromText)
    val to = parseDayEnd(toText)
    val dateError = if (from == null || to == null) "صيغة التاريخ yyyy-MM-dd (مثال 2026-12-18)" else if (to < from) "تاريخ النهاية قبل البداية" else ""

    suspend fun reload() {
        if (from == null || to == null || to < from) return
        sales = rt.repo.salesBetween(from, to)
        shownRange = "$fromText ← $toText"
    }

    ScrollFrame("المبيعات", onBack) {
        SectionCard {
            Text("الفترة", fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(fromText, { fromText = it.trim() }, "من (yyyy-MM-dd)", Modifier.weight(1f))
                Field(toText, { toText = it.trim() }, "إلى (yyyy-MM-dd)", Modifier.weight(1f))
            }
            if (dateError.isNotEmpty()) Banner(dateError, Tone.WARN)
            SecondaryButton("عرض السجل المحلي لهذه الفترة (بدون الراوتر)", Modifier.fillMaxWidth(), enabled = dateError.isEmpty()) {
                scope.launchSafe({ error = it }) { reload() }
            }
            Text("الحساب يتم داخل التطبيق: يجلب الجلسات فقط ثم يسجّل كل كرت مرة واحدة عند أول استخدام بسعره وقت إنشاء الدفعة.", fontSize = 12.sp)
            PrimaryButton(if (fetching) "جارٍ الجلب والحساب…" else "جلب المبيعات الجديدة من الراوتر", Modifier.fillMaxWidth(),
                enabled = session?.umAvailable == true && !fetching && dateError.isEmpty()) {
                fetching = true; error = ""; info = ""
                scope.launchSafe({ error = it; fetching = false }) {
                    val agg = rt.router { s ->
                        s.um.aggregateSessions(s.clockOffsetMs, TimeZone.getDefault(), isCancelled = { false })
                    }
                    val brief = rt.router { it.um.briefUsers() }
                    val priceMap = rt.repo.cardPriceMap()
                    val known = rt.repo.existingSaleUsernames()
                    val profMap = rt.profiles.value.associateBy { it.name }
                    val fresh = ArrayList<CardSaleEntity>()
                    for ((name, use) in agg) {
                        if (use.firstFromMillis == Long.MAX_VALUE) continue
                        val key = name.lowercase()
                        if (key in known) continue                     // a card is sold once
                        val row = priceMap[key]
                        val actual = brief[key]?.actualProfile.orEmpty()
                        val prof = row?.profileName?.takeIf { it.isNotBlank() } ?: actual
                        val cents = row?.priceCents ?: Money.toCents(profMap[actual]?.price ?: 0.0)
                        fresh.add(CardSaleEntity(
                            username = name, batchId = row?.batchId, profileName = prof.ifBlank { "-" }, priceCents = cents,
                            priceSource = if (row != null) "BATCH" else "PROFILE", posName = row?.posName,
                            firstUseAt = use.firstFromMillis, downloadBytes = use.downloadBytes, uploadBytes = use.uploadBytes, port = use.port
                        ))
                    }
                    rt.repo.recordSales(fresh)
                    rt.repo.log("SALES_SYNC", "سُجّلت ${fresh.size} عملية بيع جديدة", "")
                    info = "سُجّلت ${fresh.size} عملية بيع جديدة من أصل ${agg.size} كرت مستخدم."
                    reload()
                    fetching = false
                }
            }
        }
        if (info.isNotEmpty()) Banner(info, Tone.OK)
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)

        if (shownRange.isNotEmpty()) {
            val revenue = sales.sumOf { it.priceCents }
            val unpriced = sales.count { it.priceCents == 0L && it.priceSource == "PROFILE" }
            val byProfile = sales.groupBy { it.profileName }.mapValues { (_, v) -> v.size to v.sumOf { it.priceCents } }
            val byPort = sales.groupBy { it.port.ifBlank { "-" } }.mapValues { it.value.size }
            SectionCard {
                Text("نتيجة الفترة $shownRange", fontWeight = FontWeight.ExtraBold)
                Text("عدد الكروت المباعة: ${sales.size}", fontWeight = FontWeight.Bold)
                Text("إجمالي المبيعات: ${Money.format(revenue)}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("تنزيل: ${formatBytes(sales.sumOf { it.downloadBytes })}  •  رفع: ${formatBytes(sales.sumOf { it.uploadBytes })}", fontSize = 12.sp)
                if (unpriced > 0) Banner("$unpriced كرت بلا سعر مؤكد (أُنشئ خارج التطبيق وباقته غير معروفة).", Tone.WARN)
                Text("حسب الباقة", fontWeight = FontWeight.Bold)
                byProfile.forEach { (p, v) -> Text("• $p: ${v.first} كرت = ${Money.format(v.second)}", fontSize = 13.sp) }
                Text("حسب المنفذ / نقطة الدخول", fontWeight = FontWeight.Bold)
                byPort.forEach { (p, n) -> Text("• $p: $n", fontSize = 13.sp) }
                SecondaryButton("حفظ ملخص هذه الفترة في الأرشيف اليومي", Modifier.fillMaxWidth()) {
                    scope.launchSafe({ error = it }) {
                        val key = if (fromText == toText) fromText else "$fromText→$toText"
                        val pj = JSONObject().apply { byPort.forEach { (k, v) -> put(k, v) } }.toString()
                        val prj = JSONObject().apply { byProfile.forEach { (k, v) -> put(k, JSONObject().put("count", v.first).put("revenueCents", v.second)) } }.toString()
                        rt.repo.saveDaily(DailySalesArchiveEntity(
                            dateKey = key, uniqueCardsCount = sales.size, totalRevenueCents = revenue,
                            totalDownloadBytes = sales.sumOf { it.downloadBytes }, totalUploadBytes = sales.sumOf { it.uploadBytes },
                            portBreakdownJson = pj, profileBreakdownJson = prj
                        ))
                        info = "حُفظ ملخص $key (يحدّث السجل نفسه عند الحفظ مرة أخرى، بلا تكرار)."
                    }
                }
            }
        }
    }
}
