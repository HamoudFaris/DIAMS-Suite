package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import com.dianet.networkprint.ui.navigation.Routes
import com.dianet.networkprint.ui.theme.DiaColors

@Composable
private fun MenuRow(a: Pair<String, String>?, b: Pair<String, String>?, enabled: (String) -> Boolean, go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(a, b).forEach { item ->
            if (item != null) SecondaryButton(item.first, Modifier.weight(1f), enabled = enabled(item.second)) { go(item.second) }
            else androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MenuGrid(items: List<Pair<String, String>>, enabled: (String) -> Boolean, go: (String) -> Unit) {
    items.chunked(2).forEach { MenuRow(it[0], it.getOrNull(1), enabled, go) }
}

@Composable
fun HomeScreen(rt: DiaRuntime, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val incomplete by rt.repo.observeIncomplete().collectAsState(initial = emptyList())
    var pendingRemoval by remember { mutableStateOf(0) }
    var statusMsg by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { pendingRemoval = rt.repo.pendingRemovalCount() }

    val connected = session != null
    val um = session?.umAvailable == true
    val enabled: (String) -> Boolean = { route ->
        when (route) {
            Routes.UM_ADD, Routes.UM_MANAGE, Routes.UM_EXPIRED, Routes.UM_SALES, Routes.UM_PROFILES -> um
            Routes.ACTIVE, Routes.DEVICES, Routes.BLOCKED, Routes.INFO, Routes.HOTSPOT, Routes.BROADBAND, Routes.MAINTENANCE -> connected
            else -> true
        }
    }

    ScrollFrame("DiaUMS MOBILE", onBack = null, actions = {
        TextButton(onClick = onLogout) { Text(if (connected) "خروج" else "اتصال", color = Color.White, fontWeight = FontWeight.Bold) }
    }) {
        val s = session
        SectionCard {
            if (s == null) {
                Text("وضع دون اتصال: الأرشيف والطباعة والقوالب ونقاط البيع فقط.", fontWeight = FontWeight.Bold)
            } else {
                val r = s.resource
                Text("${r?.identity ?: s.host}  •  RouterOS ${r?.version ?: "?"}", fontWeight = FontWeight.ExtraBold)
                Text("${r?.boardName.orEmpty()}  •  تشغيل: ${r?.uptime.orEmpty()}  •  CPU: ${r?.cpuLoad ?: 0}%", fontSize = 12.sp)
                if (r != null) {
                    Text("القرص الحر: ${formatBytes(r.freeHddBytes)} من ${formatBytes(r.totalHddBytes)}", fontSize = 12.sp)
                    if (r.freeHddBytes in 1 until 10L * 1024 * 1024)
                        Banner("مساحة القرص قليلة جداً. عمليات User Manager وإعادة البناء قد تفشل. احذف ملفات قديمة من Files.", Tone.WARN)
                }
                if (!s.umAvailable) Banner("لم يُعثر على User Manager في هذا الراوتر.", Tone.WARN)
                SecondaryButton(if (refreshing) "جارٍ التحديث…" else "تحديث معلومات الراوتر", enabled = !refreshing) {
                    refreshing = true
                    scope.launchSafe({ statusMsg = it; refreshing = false }) {
                        rt.router { ses -> ses.resource = ses.um.resource() }
                        refreshing = false
                    }
                }
            }
        }
        if (incomplete.isNotEmpty()) Banner("لديك ${incomplete.size} دفعة غير مكتملة الإضافة. افتحها من «الأرشيف والدفعات».", Tone.WARN)
        if (pendingRemoval > 0) Banner("لديك $pendingRemoval كرت مؤرشف لم يُحذف من الراوتر بعد (الأرشيف ← المنتهية/المحذوفة).", Tone.WARN)
        if (statusMsg.isNotEmpty()) Banner(statusMsg, Tone.INFO)

        SectionCard {
            Text("User Manager", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy)
            MenuGrid(listOf(
                "إضافة كروت" to Routes.UM_ADD, "إدارة الكروت" to Routes.UM_MANAGE,
                "الكروت المنتهية" to Routes.UM_EXPIRED, "المبيعات" to Routes.UM_SALES,
                "الباقات" to Routes.UM_PROFILES, "الأرشيف والدفعات" to Routes.ARCHIVE,
                "قوالب الطباعة" to Routes.PRINT.replace("{id}", "-1"), "نقاط البيع" to Routes.POS
            ), enabled, onNavigate)
        }
        SectionCard {
            Text("الشبكة", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy)
            MenuGrid(listOf(
                "المستخدمون النشطون" to Routes.ACTIVE, "الأجهزة المتصلة" to Routes.DEVICES,
                "قائمة الحظر" to Routes.BLOCKED, "معلومات الراوتر" to Routes.INFO
            ), enabled, onNavigate)
        }
        SectionCard {
            Text("هوتسبوت وبرودباند", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy)
            MenuGrid(listOf("هوتسبوت" to Routes.HOTSPOT, "برودباند" to Routes.BROADBAND), enabled, onNavigate)
        }
        SectionCard {
            Text("صيانة", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy)
            MenuGrid(listOf("صيانة User Manager وإعادة التشغيل" to Routes.MAINTENANCE), enabled, onNavigate)
            SecondaryButton("نسخة احتياطية من الأرشيف المحلي", Modifier.fillMaxWidth()) {
                scope.launchSafe({ statusMsg = it }) {
                    val f = rt.repo.exportBackup()
                    statusMsg = "حُفظت النسخة: ${f.absolutePath}"
                }
            }
        }
    }
}
