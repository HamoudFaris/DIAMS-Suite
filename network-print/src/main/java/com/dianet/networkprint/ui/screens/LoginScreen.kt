package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.mikrotik.DiscoveredRouter
import com.dianet.core.mikrotik.MndpDiscovery
import com.dianet.networkprint.R
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import com.dianet.networkprint.ui.theme.DiaColors

@Composable
fun LoginScreen(rt: DiaRuntime, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val saved by rt.repo.observeLogins().collectAsState(initial = emptyList())
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("8728") }
    var user by remember { mutableStateOf("admin") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<DiscoveredRouter>>(emptyList()) }
    var discovering by remember { mutableStateOf(false) }

    ScrollFrame("DiaUMS MOBILE", onBack = null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Image(painterResource(R.drawable.ic_dianet_logo), contentDescription = "DiaNet", modifier = Modifier.size(96.dp))
        }
        SectionCard {
            Text("الاتصال بالراوتر (MikroTik RouterOS v6)", fontWeight = FontWeight.ExtraBold)
            Field(host, { host = it.trim() }, "عنوان الراوتر (IP)", Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(port, { port = it.filter(Char::isDigit) }, "منفذ API", Modifier.weight(1f), number = true)
                Field(user, { user = it.trim() }, "المستخدم", Modifier.weight(1f))
            }
            Field(pass, { pass = it }, "كلمة المرور", Modifier.fillMaxWidth())
            Text("المنفذ 8728 بدون تشفير، و 8729 مشفّر TLS (يتطلب تفعيل api-ssl في الراوتر).", fontSize = 12.sp, color = DiaColors.TextSecondary)
            if (error.isNotEmpty()) Banner(error, Tone.ERROR)
            PrimaryButton(if (busy) "جارٍ الاتصال…" else "اتصال", Modifier.fillMaxWidth(), enabled = !busy && host.isNotBlank()) {
                val p = port.toIntOrNull()
                if (p == null || p !in 1..65535) { error = "رقم المنفذ غير صحيح"; return@PrimaryButton }
                busy = true; error = ""
                scope.launchSafe({ error = it; busy = false }) {
                    rt.connect(host, p, user, pass)
                    rt.repo.saveLogin(host, host, p, user, pass, true)
                    busy = false
                    onDone()
                }
            }
            SecondaryButton(if (discovering) "جارٍ البحث…" else "البحث عن راوترات في الشبكة (MNDP)", Modifier.fillMaxWidth(), enabled = !discovering) {
                discovering = true
                scope.launchSafe({ error = it; discovering = false }) {
                    found = MndpDiscovery.discover()
                    discovering = false
                    if (found.isEmpty()) error = "لم يُعثر على راوتر. أدخل العنوان يدوياً."
                }
            }
            found.forEach { r ->
                TextButton(onClick = { host = r.ip }) { Text("${r.identity}  •  ${r.ip}  •  ${r.board}") }
            }
        }
        if (saved.isNotEmpty()) {
            SectionCard {
                Text("اتصالات محفوظة", fontWeight = FontWeight.ExtraBold)
                saved.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            host = s.host; port = s.apiPort.toString(); user = s.username; pass = rt.repo.loginPassword(s)
                        }, modifier = Modifier.weight(1f)) { Text("${s.host}:${s.apiPort}  (${s.username})") }
                        TextButton(onClick = { scope.launchSafe({ error = it }) { rt.repo.deleteLogin(s.id) } }) { Text("حذف", color = DiaColors.Red) }
                    }
                }
            }
        }
        SecondaryButton("الدخول دون اتصال (الأرشيف والطباعة والقوالب فقط)", Modifier.fillMaxWidth()) { onDone() }
    }
}
