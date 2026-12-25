package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.Money
import com.dianet.core.mikrotik.UmProfile
import com.dianet.core.mikrotik.UmUser
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.runtime.RemovalTask
import com.dianet.networkprint.runtime.classifyExpired
import com.dianet.networkprint.runtime.expiredSnapshot
import com.dianet.networkprint.runtime.resolveInfo
import com.dianet.networkprint.ui.common.*

private class ExpiredRow(val user: UmUser, val category: String)

@Composable
fun UmExpiredScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val removal by rt.removalRunner.state.collectAsState()
    val adding by rt.batchRunner.state.collectAsState()

    var rows by remember { mutableStateOf<List<ExpiredRow>>(emptyList()) }
    var totalUsers by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("الكل") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    val cats = listOf("الكل", "انتهت المدة", "انتهى الحجم", "انتهى وقت الاستخدام")
    val catKey = mapOf("انتهت المدة" to DiaCoreContract.EXP_VALIDITY, "انتهى الحجم" to DiaCoreContract.EXP_DATA, "انتهى وقت الاستخدام" to DiaCoreContract.EXP_TIME)
    val shown = remember(rows, filter) { rows.filter { filter == "الكل" || it.category == catKey[filter] } }
    val busy = removal.running || adding.running

    ScreenFrame("الكروت المنتهية", onBack) {
        if (session?.umAvailable != true) { Banner("تحتاج اتصالاً بالراوتر (User Manager).", Tone.ERROR); return@ScreenFrame }
        OpProgressCard(removal, onCancel = { rt.removalRunner.cancel() }, onDismiss = { rt.removalRunner.acknowledge() })
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)

        SectionCard {
            Text("يفحص الكروت المستخدمة التي انتهت (مدة/حجم/وقت) ولا يحذف شيئاً قبل أن تحدد وتؤكد. الكروت المتصلة الآن تُستثنى دائماً.", fontSize = 12.sp)
            PrimaryButton(if (loading) "جارٍ الفحص…" else "فحص الكروت المنتهية", Modifier.fillMaxWidth(), enabled = !loading && !busy) {
                loading = true; error = ""
                scope.launchSafe({ error = it; loading = false }) {
                    rt.refreshProfiles()
                    val profMap = rt.profiles.value.associateBy { it.name }
                    val users = rt.router { it.um.users() }
                    totalUsers = users.size
                    rows = users.mapNotNull { u -> classifyExpired(u, profMap)?.let { ExpiredRow(u, it) } }
                    selected = emptySet(); loaded = true; loading = false
                }
            }
        }
        if (!loaded) return@ScreenFrame

        SectionCard {
            Text("المنتهية: ${rows.size} من أصل $totalUsers كرت  •  المحدد ${selected.size}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            ChipRow(cats, filter) { filter = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("تحديد المعروض", Modifier.weight(1f)) { selected = shown.map { it.user.username }.toSet() }
                SecondaryButton("إلغاء التحديد", Modifier.weight(1f)) { selected = emptySet() }
            }
            PrimaryButton("أرشفة وحذف المحدد (${selected.size})", Modifier.fillMaxWidth(), enabled = selected.isNotEmpty() && !busy, danger = true) { confirm = true }
        }
        SectionCard(Modifier.weight(1f)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(shown, key = { it.user.id }) { r ->
                    val u = r.user
                    Row(Modifier.fillMaxWidth().clickable {
                        selected = if (u.username in selected) selected - u.username else selected + u.username
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(u.username in selected, { c -> selected = if (c) selected + u.username else selected - u.username })
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(u.username, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Text("${expiredCategoryAr(r.category)} • ${formatBytes(u.totalBytesUsed)} • ${formatDurationAr(u.uptimeUsedSec)}", fontSize = 11.sp)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    if (confirm) {
        val sel = rows.filter { it.user.username in selected }
        ConfirmDialog(
            "أرشفة وحذف ${sel.size} كرت منتهٍ؟",
            "تُحفظ الكروت أولاً في أرشيف «المنتهية» (مع الرصيد المتبقي)، ثم تُحذف من الراوتر بعد التحقق من أن حالتها لم تتغير.",
            "أرشفة وحذف", danger = true,
            onConfirm = {
                confirm = false
                if (busy) return@ConfirmDialog
                scope.launchSafe({ error = it }) {
                    val profMap: Map<String, UmProfile> = rt.profiles.value.associateBy { it.name }
                    val priceMap = rt.repo.cardPriceMap()
                    val snaps = sel.map { expiredSnapshot(it.user, it.category, resolveInfo(it.user, profMap, priceMap)) }
                    val ids = rt.repo.archiveExpired(snaps)            // write-ahead
                    val tasks = sel.mapIndexed { i, r ->
                        RemovalTask(true, ids[i], r.user.username, DiaCoreContract.KIND_UM) { fresh -> classifyExpired(fresh, profMap) != null }
                    }
                    if (rt.removalRunner.start("حذف الكروت المنتهية", tasks)) selected = emptySet()
                    else error = "عملية أخرى جارية. الكروت مؤرشفة وتُحذف لاحقاً من الأرشيف."
                }
            },
            onDismiss = { confirm = false }
        )
    }
}
