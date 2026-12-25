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
import com.dianet.core.db.Money
import com.dianet.core.mikrotik.RouterOsTimeParser
import com.dianet.core.mikrotik.UmProfile
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*

@Composable
fun UmProfilesScreen(rt: DiaRuntime, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by rt.session.collectAsState()
    val profiles by rt.profiles.collectAsState()
    var editing by remember { mutableStateOf<UmProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var validity by remember { mutableStateOf("") }
    var dataMb by remember { mutableStateOf("0") }
    var uptime by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }

    fun open(p: UmProfile?) {
        editing = p; creating = p == null; error = ""
        name = p?.name.orEmpty()
        price = p?.let { if (it.price % 1.0 == 0.0) it.price.toLong().toString() else it.price.toString() }.orEmpty()
        validity = p?.let { RouterOsTimeParser.formatDuration(it.validitySec) }.orEmpty()
        dataMb = p?.let { (it.transferLimitBytes / (1024 * 1024)).toString() } ?: "0"
        uptime = p?.let { if (it.uptimeLimitSec > 0) RouterOsTimeParser.formatDuration(it.uptimeLimitSec) else "0" } ?: "0"
    }

    ScrollFrame("باقات User Manager", onBack) {
        if (session?.umAvailable != true) { Banner("تحتاج اتصالاً بالراوتر (User Manager).", Tone.ERROR); return@ScrollFrame }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("باقة جديدة", Modifier.weight(1f)) { open(null) }
            SecondaryButton(if (busy) "…" else "تحديث القائمة", Modifier.weight(1f), enabled = !busy) {
                busy = true
                scope.launchSafe({ error = it; busy = false }) { rt.refreshProfiles(); busy = false }
            }
        }
        if (info.isNotEmpty()) Banner(info, Tone.OK)
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)

        if (creating || editing != null) {
            SectionCard {
                Text(if (creating) "باقة جديدة" else "تعديل ${editing?.name}", fontWeight = FontWeight.ExtraBold)
                Field(name, { name = it.trim() }, "اسم الباقة", Modifier.fillMaxWidth(), enabled = creating)
                Field(price, { price = it }, "السعر", Modifier.fillMaxWidth(), decimal = true)
                Field(validity, { validity = it.trim() }, "الصلاحية (مثال: 30d أو 12h أو 1d12h)", Modifier.fillMaxWidth())
                Field(dataMb, { dataMb = it.filter(Char::isDigit) }, "حجم البيانات بالميغابايت (0 = مفتوح)", Modifier.fillMaxWidth(), number = true)
                Field(uptime, { uptime = it.trim() }, "وقت الاستخدام (مثال 5h، 0 = مفتوح)", Modifier.fillMaxWidth())
                Banner("تغيير السعر لا يغيّر الدفعات السابقة: سعر كل دفعة يُحفظ لحظة إنشائها.", Tone.INFO)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("حفظ", Modifier.weight(1f), enabled = !busy) {
                        val pr = price.replace(',', '.').toDoubleOrNull()
                        val vs = RouterOsTimeParser.parseDurationSeconds(validity)
                        val up = if (uptime == "0" || uptime.isBlank()) 0L else RouterOsTimeParser.parseDurationSeconds(uptime)
                        when {
                            name.isBlank() -> error = "اسم الباقة مطلوب"
                            creating && profiles.any { it.name.equals(name, true) } -> error = "اسم الباقة مستخدم"
                            pr == null || pr < 0 -> error = "السعر مطلوب ويجب أن يكون رقماً"
                            vs <= 0 -> error = "الصلاحية مطلوبة (مثال 30d)"
                            else -> { error = ""; confirmSave = true }
                        }
                    }
                    SecondaryButton("إغلاق", Modifier.weight(1f)) { editing = null; creating = false }
                }
            }
        }

        profiles.forEach { p ->
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.name, fontWeight = FontWeight.ExtraBold)
                    TextButton(onClick = { open(p) }) { Text("تعديل") }
                }
                Text("السعر ${Money.format(Money.toCents(p.price))}  •  صلاحية ${formatDurationAr(p.validitySec)}  •  حجم ${if (p.transferLimitBytes > 0) formatBytes(p.transferLimitBytes) else "مفتوح"}  •  وقت ${if (p.uptimeLimitSec > 0) formatDurationAr(p.uptimeLimitSec) else "مفتوح"}", fontSize = 12.sp)
            }
        }
    }

    if (confirmSave) {
        ConfirmDialog("حفظ الباقة", "سيُرسل الحفظ إلى الراوتر الآن.", "حفظ",
            onConfirm = {
                confirmSave = false
                busy = true
                scope.launchSafe({ error = it; busy = false }) {
                    val pr = price.replace(',', '.').toDouble()
                    val vs = RouterOsTimeParser.parseDurationSeconds(validity)
                    val up = if (uptime == "0" || uptime.isBlank()) 0L else RouterOsTimeParser.parseDurationSeconds(uptime)
                    val bytes = (dataMb.toLongOrNull() ?: 0L) * 1024 * 1024
                    val ex = editing
                    rt.router { it.um.saveProfile(ex, it.customer, name, pr, vs, bytes, up) }
                    rt.refreshProfiles()
                    rt.repo.log("PROFILE_SAVE", "حفظ الباقة $name", "price=$pr validity=$validity")
                    info = "حُفظت الباقة $name"
                    editing = null; creating = false; busy = false
                }
            }, onDismiss = { confirmSave = false })
    }
}
