package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import com.dianet.networkprint.ui.theme.DiaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PosScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list by rt.repo.observePos().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<Long?>(null) }
    ScrollFrame("نقاط البيع", onBack) {
        SectionCard {
            Field(name, { name = it }, "اسم نقطة البيع", Modifier.fillMaxWidth())
            if (error.isNotEmpty()) Banner(error, Tone.ERROR)
            PrimaryButton("إضافة", Modifier.fillMaxWidth()) {
                val n = name.trim()
                if (n.isEmpty()) { error = "الاسم مطلوب"; return@PrimaryButton }
                if (list.any { it.name.equals(n, true) }) { error = "الاسم موجود"; return@PrimaryButton }
                error = ""
                scope.launchSafe({ error = it }) { rt.repo.addPos(n); name = "" }
            }
        }
        list.forEach { p ->
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.name, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { del = p.id }) { Text("حذف", color = DiaColors.Red) }
                }
            }
        }
        Text("حذف نقطة بيع لا يغيّر الدفعات المسجلة سابقاً باسمها.", fontSize = 12.sp)
    }
    del?.let { id ->
        ConfirmDialog("حذف نقطة البيع", "هل أنت متأكد؟", "حذف", danger = true,
            onConfirm = { del = null; scope.launchSafe({ error = it }) { rt.repo.deletePos(id) } }, onDismiss = { del = null })
    }
}

/**
 * Guided maintenance: 1) save a User Manager database copy, 2) rebuild it, 3) reboot.
 * Every step is a separate confirmed button; nothing runs automatically.
 */
@Composable
fun MaintenanceScreen(rt: DiaRuntime, onBack: () -> Unit, onLogout: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val adding by rt.batchRunner.state.collectAsState()
    val removal by rt.removalRunner.state.collectAsState()
    var step by remember { mutableStateOf(0) }       // 0 idle, 1 saving, 2 rebuilding, 3 rebooting
    var saved by remember { mutableStateOf(false) }
    var rebuilt by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val busyRouter = adding.running || removal.running
    val free = session?.resource?.freeHddBytes ?: 0L

    ScrollFrame("صيانة User Manager وإعادة التشغيل", onBack) {
        val s = session
        if (s == null) { Banner("تحتاج اتصالاً بالراوتر.", Tone.ERROR); return@ScrollFrame }
        if (busyRouter) Banner("عملية إضافة/حذف جارية. انتظر انتهاءها قبل الصيانة.", Tone.WARN)
        SectionCard {
            Text("القرص الحر في الراوتر: ${formatBytes(free)}", fontWeight = FontWeight.Bold)
            if (free in 1 until 20L * 1024 * 1024) Banner("المساحة الحرة قليلة. إعادة البناء تحتاج مساحة مؤقتة؛ احذف ملفات/نسخ قديمة من Files أولاً.", Tone.WARN)
            Text("الترتيب الموصى به: 1) نسخة احتياطية  2) إعادة بناء قاعدة البيانات  3) إعادة تشغيل الراوتر. ستنقطع الشبكة عن الزبائن أثناء إعادة التشغيل.", fontSize = 12.sp)
        }
        if (msg.isNotEmpty()) Banner(msg, Tone.OK)
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        SectionCard {
            Text("1) نسخة احتياطية من قاعدة User Manager", fontWeight = FontWeight.ExtraBold)
            SecondaryButton(if (step == 1) "جارٍ الحفظ…" else "حفظ نسخة في الراوتر", Modifier.fillMaxWidth(), enabled = step == 0 && !busyRouter) { confirm = "save" }
        }
        SectionCard {
            Text("2) إعادة بناء قاعدة البيانات (Rebuild)", fontWeight = FontWeight.ExtraBold)
            Text("قد تستغرق عدة دقائق. لا تُغلق التطبيق أو تقطع الاتصال.", fontSize = 12.sp)
            PrimaryButton(if (step == 2) "جارٍ إعادة البناء…" else "إعادة البناء", Modifier.fillMaxWidth(), enabled = step == 0 && saved && !busyRouter, danger = true) { confirm = "rebuild" }
            if (!saved) Text("يُفعَّل بعد حفظ النسخة الاحتياطية في الخطوة 1.", fontSize = 12.sp)
        }
        SectionCard {
            Text("3) إعادة تشغيل الراوتر", fontWeight = FontWeight.ExtraBold)
            PrimaryButton(if (step == 3) "جارٍ إعادة التشغيل…" else "إعادة تشغيل الراوتر", Modifier.fillMaxWidth(), enabled = step == 0 && !busyRouter, danger = true) { confirm = "reboot" }
            if (rebuilt) Banner("تمت إعادة البناء. يُنصح بإعادة التشغيل الآن.", Tone.INFO)
        }
    }

    if (confirm.isNotEmpty()) {
        val (title, text) = when (confirm) {
            "save" -> "حفظ نسخة احتياطية" to "سيحفظ الراوتر نسخة من قاعدة User Manager على قرصه."
            "rebuild" -> "إعادة بناء قاعدة البيانات" to "عملية صيانة ثقيلة على قاعدة بيانات User Manager. تأكد من وجود النسخة الاحتياطية. متابعة؟"
            else -> "إعادة تشغيل الراوتر" to "سينقطع الإنترنت عن كل الزبائن لدقائق. متابعة؟"
        }
        ConfirmDialog(title, text, "نعم، تابع", danger = confirm != "save",
            onConfirm = {
                val what = confirm; confirm = ""; error = ""; msg = ""
                scope.launchSafe({ error = it; step = 0 }) {
                    when (what) {
                        "save" -> {
                            step = 1
                            val name = "um_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            rt.router { it.um.databaseSave(name) }
                            saved = true; msg = "حُفظت النسخة باسم $name في الراوتر."
                            rt.repo.log("UM_DB_SAVE", "نسخة User Manager", name)
                        }
                        "rebuild" -> {
                            step = 2
                            rt.router { it.um.databaseRebuild() }
                            rebuilt = true; msg = "اكتملت إعادة البناء بنجاح."
                            rt.repo.log("UM_DB_REBUILD", "إعادة بناء قاعدة User Manager", "")
                        }
                        else -> {
                            step = 3
                            rt.repo.log("ROUTER_REBOOT", "إعادة تشغيل الراوتر", "")
                            rt.router { it.um.reboot() }
                            step = 0
                            onLogout()
                        }
                    }
                    step = 0
                }
            }, onDismiss = { confirm = "" })
    }
}
