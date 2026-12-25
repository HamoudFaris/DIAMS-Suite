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
import com.dianet.core.mikrotik.UmProfile
import com.dianet.core.mikrotik.UmUser
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.runtime.RemovalTask
import com.dianet.networkprint.runtime.deletedSnapshot
import com.dianet.networkprint.runtime.resolveInfo
import com.dianet.networkprint.ui.common.*

@Composable
fun UmManageCardsScreen(rt: DiaRuntime, onBack: () -> Unit, onPrintAdhoc: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val removal by rt.removalRunner.state.collectAsState()
    val adding by rt.batchRunner.state.collectAsState()

    var users by remember { mutableStateOf<List<UmUser>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("الكل") }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    val filters = listOf("الكل", "مستخدم", "غير مستخدم", "متصل الآن", "بلا باقة فعّالة")
    val shown = remember(users, filter, query) {
        users.filter { u ->
            val okFilter = when (filter) {
                "مستخدم" -> u.wasUsed
                "غير مستخدم" -> !u.wasUsed
                "متصل الآن" -> u.activeSessions > 0
                "بلا باقة فعّالة" -> u.actualProfile.isBlank()
                else -> true
            }
            okFilter && (query.isBlank() || u.username.contains(query.trim(), true) || u.comment.contains(query.trim(), true))
        }
    }
    val busy = removal.running || adding.running

    ScreenFrame("إدارة الكروت", onBack) {
        if (session?.umAvailable != true) { Banner("تحتاج اتصالاً بالراوتر (User Manager).", Tone.ERROR); return@ScreenFrame }
        OpProgressCard(removal, onCancel = { rt.removalRunner.cancel() }, onDismiss = { rt.removalRunner.acknowledge() })
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)

        SectionCard {
            PrimaryButton(if (loading) "جارٍ التحميل…" else if (loaded) "إعادة تحميل الكروت من الراوتر" else "تحميل الكروت من الراوتر",
                Modifier.fillMaxWidth(), enabled = !loading && !busy) {
                loading = true; error = ""
                scope.launchSafe({ error = it; loading = false }) {
                    users = rt.router { it.um.users() }
                    selected = emptySet(); loaded = true; loading = false
                }
            }
            if (!loaded) Text("لا يُحمَّل شيء تلقائياً لتخفيف الحمل على الراوتر والهاتف.", fontSize = 12.sp)
        }
        if (!loaded) return@ScreenFrame

        SectionCard {
            ChipRow(filters, filter) { filter = it }
            Field(query, { query = it }, "بحث (اسم المستخدم أو الملاحظة)", Modifier.fillMaxWidth())
            Text("المعروض ${shown.size} من ${users.size}  •  المحدد ${selected.size}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("تحديد المعروض", Modifier.weight(1f)) { selected = shown.map { it.username }.toSet() }
                SecondaryButton("إلغاء التحديد", Modifier.weight(1f)) { selected = emptySet() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("طباعة المحدد", Modifier.weight(1f), enabled = selected.isNotEmpty()) {
                    rt.adhocPrintCards = users.filter { it.username in selected }.map { it.username to it.password }
                    rt.adhocPrintProfile = users.firstOrNull { it.username in selected }?.actualProfile.orEmpty()
                    onPrintAdhoc()
                }
                PrimaryButton("حذف المحدد", Modifier.weight(1f), enabled = selected.isNotEmpty() && !busy, danger = true) { confirmDelete = true }
            }
        }

        SectionCard(Modifier.weight(1f)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(shown, key = { it.id }) { u ->
                    Row(Modifier.fillMaxWidth().clickable {
                        selected = if (u.username in selected) selected - u.username else selected + u.username
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(u.username in selected, { c -> selected = if (c) selected + u.username else selected - u.username })
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(u.username, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Text("${u.actualProfile.ifBlank { "بلا باقة" }} • ${formatBytes(u.totalBytesUsed)} • ${formatDurationAr(u.uptimeUsedSec)}" +
                                (if (u.activeSessions > 0) " • متصل" else ""), fontSize = 11.sp)
                        }
                        Text(if (u.wasUsed) "مستخدم" else "جديد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    if (confirmDelete) {
        val sel = users.filter { it.username in selected }
        val usedCount = sel.count { it.wasUsed }
        val activeCount = sel.count { it.activeSessions > 0 }
        ConfirmDialog(
            title = "حذف ${sel.size} كرت من الراوتر؟",
            text = "منها $usedCount مستخدمة و $activeCount متصلة الآن.\nتُؤرشف الكروت محلياً أولاً (بكلمات مرورها وأرصدتها) ويمكن استعادتها من «الأرشيف ← المحذوفة».",
            confirmText = "احذف", danger = true,
            onConfirm = {
                confirmDelete = false
                if (busy) return@ConfirmDialog
                scope.launchSafe({ error = it }) {
                    val profMap: Map<String, UmProfile> = rt.profiles.value.associateBy { it.name }
                    val priceMap = rt.repo.cardPriceMap()
                    val snaps = sel.map { deletedSnapshot(it, "MANUAL", resolveInfo(it, profMap, priceMap)) }
                    val ids = rt.repo.archiveDeleted(snaps)          // write-ahead: archived BEFORE removal
                    val tasks = sel.mapIndexed { i, u -> RemovalTask(false, ids[i], u.username, DiaCoreContract.KIND_UM) }
                    if (rt.removalRunner.start("حذف الكروت المحددة", tasks)) {
                        selected = emptySet()   // press "reload" after the operation to see the router state
                    } else error = "عملية أخرى جارية. الكروت مؤرشفة وتُحذف لاحقاً من الأرشيف."
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
