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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dianet.core.mikrotik.ActiveSession
import com.dianet.core.mikrotik.BlockedRow
import com.dianet.core.mikrotik.DeviceRow
import com.dianet.core.mikrotik.HotspotActive
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import com.dianet.networkprint.ui.theme.DiaColors

/** Every list here is loaded ONLY when the button is pressed (nothing is fetched automatically). */
@Composable
fun ActiveUsersScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    var um by remember { mutableStateOf<List<ActiveSession>?>(null) }
    var hs by remember { mutableStateOf<List<HotspotActive>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    ScrollFrame("المستخدمون النشطون", onBack) {
        if (session == null) { Banner("تحتاج اتصالاً بالراوتر.", Tone.ERROR); return@ScrollFrame }
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        SectionCard {
            Text("اضغط الزر لجلب القائمة من الراوتر.", fontSize = 12.sp)
            PrimaryButton(if (loading) "جارٍ الجلب…" else "إظهار المستخدمين النشطين", Modifier.fillMaxWidth(), enabled = !loading) {
                loading = true; error = ""
                scope.launchSafe({ error = it; loading = false }) {
                    um = if (session?.umAvailable == true) rt.router { it.um.activeSessions() } else emptyList()
                    hs = try { rt.router { it.extras.hotspotActive() } } catch (e: Exception) { emptyList() }
                    loading = false
                }
            }
        }
        um?.let { list ->
            SectionCard {
                Text("User Manager: ${list.size} جلسة نشطة", fontWeight = FontWeight.ExtraBold)
                list.forEach { Text("${it.username} • ${it.hostIp} • ${it.mac} • ${formatDurationAr(it.uptimeSec)} • ↓${formatBytes(it.downloadBytes)}", fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
            }
        }
        hs?.let { list ->
            SectionCard {
                Text("هوتسبوت: ${list.size} نشط", fontWeight = FontWeight.ExtraBold)
                list.forEach { Text("${it.user} • ${it.address} • ${it.mac} • ${formatDurationAr(it.uptimeSec)}", fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
fun DevicesScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    var list by remember { mutableStateOf<List<DeviceRow>?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    ScrollFrame("الأجهزة المتصلة", onBack) {
        if (session == null) { Banner("تحتاج اتصالاً بالراوتر.", Tone.ERROR); return@ScrollFrame }
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        SectionCard {
            Text("يجمع الأجهزة من ARP وDHCP والهوتسبوت والجيران (Neighbors) ويربطها بعنوان MAC لإظهار الاسم عند توفره.", fontSize = 12.sp)
            PrimaryButton(if (loading) "جارٍ الجلب…" else "إظهار الأجهزة المتصلة", Modifier.fillMaxWidth(), enabled = !loading) {
                loading = true; error = ""
                scope.launchSafe({ error = it; loading = false }) { list = rt.router { it.extras.devices() }; loading = false }
            }
        }
        list?.let { all ->
            Field(query, { query = it }, "بحث (IP / MAC / اسم)", Modifier.fillMaxWidth())
            val shown = all.filter { query.isBlank() || it.ip.contains(query) || it.mac.contains(query, true) || it.name.contains(query, true) }
            SectionCard {
                Text("${shown.size} جهاز", fontWeight = FontWeight.ExtraBold)
                shown.forEach { Text("${it.ip.ifBlank { "-" }} • ${it.mac} • ${it.name.ifBlank { "بلا اسم" }} • ${it.source}", fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
fun BlockedScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    var list by remember { mutableStateOf<List<BlockedRow>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var unblock by remember { mutableStateOf<BlockedRow?>(null) }
    ScrollFrame("قائمة الحظر", onBack) {
        if (session == null) { Banner("تحتاج اتصالاً بالراوتر.", Tone.ERROR); return@ScrollFrame }
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        if (info.isNotEmpty()) Banner(info, Tone.OK)
        SectionCard {
            Text("يعرض المحظورين في Hotspot IP-Binding وقوائم العناوين (Address List) التي يحتوي اسمها على block.", fontSize = 12.sp)
            PrimaryButton(if (loading) "جارٍ الجلب…" else "إظهار قوائم الحظر", Modifier.fillMaxWidth(), enabled = !loading) {
                loading = true; error = ""
                scope.launchSafe({ error = it; loading = false }) { list = rt.router { it.extras.blocked() }; loading = false }
            }
        }
        list?.let { all ->
            SectionCard {
                Text("${all.size} عنصر محظور", fontWeight = FontWeight.ExtraBold)
                all.forEach { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${r.target} • ${r.kind} ${r.comment}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { unblock = r }) { Text("رفع الحظر", color = DiaColors.Red) }
                    }
                }
            }
        }
    }
    unblock?.let { r ->
        ConfirmDialog("رفع الحظر", "رفع الحظر عن ${r.target}؟", "رفع", danger = true,
            onConfirm = {
                unblock = null
                scope.launchSafe({ error = it }) {
                    rt.router { it.extras.unblock(r) }
                    rt.repo.log("UNBLOCK", "رفع حظر ${r.target}", r.kind)
                    list = rt.router { it.extras.blocked() }; info = "رُفع الحظر عن ${r.target}"
                }
            }, onDismiss = { unblock = null })
    }
}

@Composable
fun RouterInfoScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var diag by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    ScrollFrame("معلومات الراوتر", onBack) {
        val s = session
        if (s == null) { Banner("تحتاج اتصالاً بالراوتر.", Tone.ERROR); return@ScrollFrame }
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        SectionCard {
            PrimaryButton(if (loading) "جارٍ التحديث…" else "تحديث المعلومات", Modifier.fillMaxWidth(), enabled = !loading) {
                loading = true
                scope.launchSafe({ error = it; loading = false }) {
                    val r = rt.router { it.um.resource().also { x -> it.resource = x } }
                    text = "الاسم: ${r.identity}\nالإصدار: ${r.version}\nاللوحة: ${r.boardName}\nمدة التشغيل: ${r.uptime}\nالمعالج: ${r.cpuLoad}%\n" +
                        "الذاكرة: ${formatBytes(r.freeMemoryBytes)} / ${formatBytes(r.totalMemoryBytes)}\nالقرص: ${formatBytes(r.freeHddBytes)} / ${formatBytes(r.totalHddBytes)}"
                    loading = false
                }
            }
            if (text.isNotEmpty()) Text(text, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }
        SectionCard {
            Text("فحص التوافق (للقراءة فقط)", fontWeight = FontWeight.ExtraBold)
            Text("يعرض أول مستخدم وأول جلسة وأول باقة بحقولها كما يرسلها الراوتر، للتأكد من أسماء الحقول في إصدارك.", fontSize = 12.sp)
            SecondaryButton("تشغيل الفحص", Modifier.fillMaxWidth(), enabled = s.umAvailable) {
                scope.launchSafe({ error = it }) {
                    diag = rt.router { ses ->
                        val sb = StringBuilder()
                        fun dump(title: String, words: List<String>) {
                            sb.append("== ").append(title).append('\n')
                            val rows = ses.client.read(words, 60000).rows
                            sb.append("(").append(rows.size).append(" صف)\n")
                            rows.firstOrNull()?.toSortedMap()?.forEach { (k, v) -> sb.append(k).append(" = ").append(v).append('\n') }
                        }
                        dump("user", listOf("/tool/user-manager/user/print"))
                        dump("session", listOf("/tool/user-manager/session/print"))
                        dump("profile", listOf("/tool/user-manager/profile/print"))
                        dump("limitation", listOf("/tool/user-manager/profile/limitation/print"))
                        sb.toString()
                    }
                }
            }
            if (diag.isNotEmpty()) Text(diag, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
    }
}
