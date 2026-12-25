package com.dianet.management

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.CoreProviderClient
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private typealias Row2 = Map<String, Any?>
private fun Row2.s(k: String): String = this[k]?.toString().orEmpty()
private fun Row2.l(k: String): Long = (this[k] as? Long) ?: 0L
private fun fmt(ms: Long): String = if (ms <= 0) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

private val Navy = Color(0xFF0F2A4A)
private val Coral = Color(0xFFE8553F)

class ManagementMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { ManagementApp() }
            }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    if (on) Button(onClick = onClick) { Text(text, fontSize = 12.sp) } else OutlinedButton(onClick = onClick) { Text(text, fontSize = 12.sp) }
}

@Composable
private fun Box2(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() } }
}

@Composable
private fun ManagementApp() {
    val ctx = LocalContext.current
    val client = remember { CoreProviderClient(ctx) }
    var available by remember { mutableStateOf(true) }
    var tick by remember { mutableStateOf(0) }
    val tabs = listOf("نظرة عامة", "الدفعات", "المنتهية", "المحذوفة", "المبيعات")
    var tab by remember { mutableStateOf(tabs[0]) }
    var onlyUndecided by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    var batches by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var expired by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var deleted by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var sales by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var daily by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var log by remember { mutableStateOf<List<Row2>>(emptyList()) }

    DisposableEffect(Unit) {
        val offs = listOf(DiaCoreContract.T_BATCHES, DiaCoreContract.T_EXPIRED, DiaCoreContract.T_DELETED, DiaCoreContract.T_SALES, DiaCoreContract.T_DAILY)
            .map { t -> client.observe(t) { tick++ } }
        onDispose { offs.forEach { it() } }
    }
    LaunchedEffect(tick) {
        try {
            withContext(Dispatchers.IO) {
                available = client.isAvailable()
                if (available) {
                    batches = client.query(DiaCoreContract.T_BATCHES, order = "createdAt DESC")
                    expired = client.query(DiaCoreContract.T_EXPIRED, order = "archivedAt DESC")
                    deleted = client.query(DiaCoreContract.T_DELETED, order = "deletedAt DESC")
                    sales = client.query(DiaCoreContract.T_SALES, order = "firstUseAt DESC")
                    daily = client.query(DiaCoreContract.T_DAILY, order = "dateKey DESC")
                    log = client.query(DiaCoreContract.T_LOG, order = "createdAt DESC")
                }
            }
            error = ""
        } catch (e: Exception) { error = "تعذر قراءة بيانات DiaUMS MOBILE: ${e.message}" }
    }

    fun setDisp(table: String, id: Long, d: String) { Thread { try { client.setDisposition(table, id, d) } catch (_: Exception) {} }.start() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF4F6FA)).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Navy).padding(14.dp)) {
            Text("DiaNet Management", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!available) {
                Box2 {
                    Text("لم يُعثر على DiaUMS MOBILE.", fontWeight = FontWeight.ExtraBold, color = Color(0xFFB91C1C))
                    Text("ثبّت تطبيق الطباعة (DiaUMS MOBILE) الموقَّع بنفس المفتاح، وافتحه مرة واحدة على الأقل. هذا التطبيق يقرأ بياناته منه ولا ينشئ قاعدة بيانات خاصة به.", fontSize = 13.sp)
                    Button(onClick = { tick++ }) { Text("إعادة المحاولة") }
                }
                return@Column
            }
            if (error.isNotEmpty()) Text(error, color = Color(0xFFB91C1C))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEach { Chip(it, it == tab) { tab = it } }
            }
            when (tab) {
                "نظرة عامة" -> {
                    val startOfDay = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    val todaySales = sales.filter { it.l("firstUseAt") >= startOfDay }
                    Box2 {
                        Text("اليوم", fontWeight = FontWeight.ExtraBold)
                        Text("${todaySales.size} كرت مباع • ${Money.format(todaySales.sumOf { it.l("priceCents") })}")
                    }
                    Box2 {
                        Text("الدفعات", fontWeight = FontWeight.ExtraBold)
                        Text("الكل ${batches.size} • غير مكتملة ${batches.count { it.s("status") != DiaCoreContract.BATCH_COMPLETE }} • بانتظار الاعتماد ${batches.count { it.s("accountingStatus") == DiaCoreContract.ACC_PENDING && it.l("addedCount") > 0 }}")
                    }
                    Box2 {
                        Text("الأرشيف", fontWeight = FontWeight.ExtraBold)
                        Text("منتهية ${expired.size} (غير محدد ${expired.count { it.s("disposition") == DiaCoreContract.DISP_UNDECIDED }}) • محذوفة ${deleted.size} (غير محدد ${deleted.count { it.s("disposition") == DiaCoreContract.DISP_UNDECIDED }})")
                        Text("بانتظار الحذف من الراوتر: ${expired.count { it.s("removalStatus") == DiaCoreContract.REMOVAL_PENDING } + deleted.count { it.s("removalStatus") == DiaCoreContract.REMOVAL_PENDING }}")
                    }
                    Box2 {
                        Text("آخر العمليات", fontWeight = FontWeight.ExtraBold)
                        log.take(6).forEach { Text("${fmt(it.l("createdAt"))} • ${it.s("summary")}", fontSize = 12.sp) }
                    }
                }
                "الدفعات" -> batches.forEach { b ->
                    Box2 {
                        Text("${b.s("profileName")} • ${b.l("addedCount")}/${b.l("requestedCount")} • ${b.s("status")}", fontWeight = FontWeight.Bold)
                        Text("${fmt(b.l("createdAt"))} • سعر ${Money.format(b.l("priceCents"))} • ${b.s("posName").ifBlank { "-" }}", fontSize = 12.sp)
                        Text("المحاسبة: ${b.s("accountingStatus")} ${b.s("distributorName")}", fontSize = 12.sp)
                    }
                }
                "المنتهية", "المحذوفة" -> {
                    val isExp = tab == "المنتهية"
                    val rows = (if (isExp) expired else deleted).filter { !onlyUndecided || it.s("disposition") == DiaCoreContract.DISP_UNDECIDED }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip(if (onlyUndecided) "غير المحدد فقط" else "الكل", true) { onlyUndecided = !onlyUndecided } }
                    Text("${rows.size} كرت", fontWeight = FontWeight.Bold)
                    rows.take(200).forEach { r ->
                        Box2 {
                            Text("${r.s("username")} • ${r.s("profileName")} • ${if (isExp) r.s("category") else r.s("reason")}", fontWeight = FontWeight.Bold)
                            Text("سعر ${Money.format(r.l("priceCents"))} • متبقي ${r.l("remainingBytes") / (1024 * 1024)} MB • القرار: ${r.s("disposition")}", fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val table = if (isExp) DiaCoreContract.T_EXPIRED else DiaCoreContract.T_DELETED
                                Chip("مبيع", r.s("disposition") == DiaCoreContract.DISP_SOLD) { setDisp(table, r.l("id"), DiaCoreContract.DISP_SOLD) }
                                Chip("مرتجع", r.s("disposition") == DiaCoreContract.DISP_RETURNED) { setDisp(table, r.l("id"), DiaCoreContract.DISP_RETURNED) }
                                Chip("خسارة", r.s("disposition") == DiaCoreContract.DISP_LOSS) { setDisp(table, r.l("id"), DiaCoreContract.DISP_LOSS) }
                            }
                        }
                    }
                }
                else -> {
                    Box2 {
                        Text("المبيعات المسجلة", fontWeight = FontWeight.ExtraBold)
                        Text("${sales.size} كرت • ${Money.format(sales.sumOf { it.l("priceCents") })}")
                    }
                    daily.take(60).forEach { d ->
                        Box2 { Text("${d.s("dateKey")} • ${d.l("uniqueCardsCount")} كرت • ${Money.format(d.l("totalRevenueCents"))}") }
                    }
                }
            }
        }
    }
}
