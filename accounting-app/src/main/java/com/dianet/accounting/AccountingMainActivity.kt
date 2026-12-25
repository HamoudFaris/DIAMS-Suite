package com.dianet.accounting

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import java.util.Date
import java.util.Locale

private typealias Row2 = Map<String, Any?>
private fun Row2.s(k: String): String = this[k]?.toString().orEmpty()
private fun Row2.l(k: String): Long = (this[k] as? Long) ?: 0L
private fun fmt(ms: Long): String = if (ms <= 0) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
private val Navy = Color(0xFF0F2A4A)

class AccountingMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { AccountingApp() }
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
private fun AccountingApp() {
    val ctx = LocalContext.current
    val client = remember { CoreProviderClient(ctx) }
    var available by remember { mutableStateOf(true) }
    var tick by remember { mutableStateOf(0) }
    val tabs = listOf("بانتظار الاعتماد", "المعتمدة", "الملخص المالي")
    var tab by remember { mutableStateOf(tabs[0]) }
    var error by remember { mutableStateOf("") }
    var batches by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var sales by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var expired by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var deleted by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var distributorFor by remember { mutableStateOf<Row2?>(null) }
    var distributor by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val offs = listOf(DiaCoreContract.T_BATCHES, DiaCoreContract.T_SALES, DiaCoreContract.T_EXPIRED, DiaCoreContract.T_DELETED).map { t -> client.observe(t) { tick++ } }
        onDispose { offs.forEach { it() } }
    }
    LaunchedEffect(tick) {
        try {
            withContext(Dispatchers.IO) {
                available = client.isAvailable()
                if (available) {
                    batches = client.query(DiaCoreContract.T_BATCHES, order = "createdAt DESC")
                    sales = client.query(DiaCoreContract.T_SALES)
                    expired = client.query(DiaCoreContract.T_EXPIRED)
                    deleted = client.query(DiaCoreContract.T_DELETED)
                }
            }
            error = ""
        } catch (e: Exception) { error = "تعذر قراءة بيانات DiaUMS MOBILE: ${e.message}" }
    }

    fun decide(b: Row2, status: String, dist: String) {
        Thread {
            try {
                client.setBatchAccounting(b.l("id"), status)
                if (dist.isNotBlank()) client.setBatchDistributor(b.l("id"), dist)
            } catch (_: Exception) {}
        }.start()
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFF4F6FA)).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Navy).padding(14.dp)) {
            Text("DiaNet Accounting", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!available) {
                Box2 {
                    Text("لم يُعثر على DiaUMS MOBILE.", fontWeight = FontWeight.ExtraBold, color = Color(0xFFB91C1C))
                    Text("ثبّت تطبيق الطباعة (DiaUMS MOBILE) الموقَّع بنفس المفتاح وافتحه مرة واحدة. يقرأ هذا التطبيق بياناته منه.", fontSize = 13.sp)
                    Button(onClick = { tick++ }) { Text("إعادة المحاولة") }
                }
                return@Column
            }
            if (error.isNotEmpty()) Text(error, color = Color(0xFFB91C1C))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEach { Chip(it, it == tab) { tab = it } }
            }
            when (tab) {
                "بانتظار الاعتماد" -> {
                    val pending = batches.filter { it.s("accountingStatus") == DiaCoreContract.ACC_PENDING && it.l("addedCount") > 0 }
                    Text("${pending.size} دفعة بانتظار القرار", fontWeight = FontWeight.ExtraBold)
                    pending.forEach { b ->
                        Box2 {
                            Text("${b.s("profileName")} • ${b.l("addedCount")} كرت مضاف من ${b.l("requestedCount")}", fontWeight = FontWeight.Bold)
                            Text("${fmt(b.l("createdAt"))} • سعر الكرت ${Money.format(b.l("priceCents"))} • القيمة ${Money.format(b.l("priceCents") * b.l("addedCount"))}", fontSize = 12.sp)
                            Text("نقطة البيع: ${b.s("posName").ifBlank { "-" }} • الحالة: ${b.s("status")}", fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = { distributor = b.s("distributorName"); distributorFor = b }) { Text("اعتماد للموزّع") }
                                OutlinedButton(onClick = { decide(b, DiaCoreContract.ACC_REJECTED, "") }) { Text("رفض") }
                            }
                        }
                    }
                }
                "المعتمدة" -> batches.filter { it.s("accountingStatus") != DiaCoreContract.ACC_PENDING }.forEach { b ->
                    Box2 {
                        Text("${b.s("profileName")} • ${b.l("addedCount")} كرت • ${b.s("accountingStatus")}", fontWeight = FontWeight.Bold)
                        Text("الموزّع: ${b.s("distributorName").ifBlank { "-" }} • القيمة ${Money.format(b.l("priceCents") * b.l("addedCount"))}", fontSize = 12.sp)
                        OutlinedButton(onClick = { decide(b, DiaCoreContract.ACC_PENDING, "") }) { Text("إعادة إلى الانتظار") }
                    }
                }
                else -> {
                    val approved = batches.filter { it.s("accountingStatus") == DiaCoreContract.ACC_APPROVED }
                    fun disp(rows: List<Row2>, d: String) = rows.filter { it.s("disposition") == d }.sumOf { it.l("priceCents") }
                    Box2 {
                        Text("الدفعات المعتمدة", fontWeight = FontWeight.ExtraBold)
                        Text("${approved.size} دفعة • قيمة الكروت ${Money.format(approved.sumOf { it.l("priceCents") * it.l("addedCount") })}")
                    }
                    Box2 {
                        Text("المبيعات المسجلة (أول استخدام)", fontWeight = FontWeight.ExtraBold)
                        Text("${sales.size} كرت • ${Money.format(sales.sumOf { it.l("priceCents") })}")
                    }
                    Box2 {
                        Text("قرارات الكروت المؤرشفة (منتهية + محذوفة)", fontWeight = FontWeight.ExtraBold)
                        Text("مبيع: ${Money.format(disp(expired, DiaCoreContract.DISP_SOLD) + disp(deleted, DiaCoreContract.DISP_SOLD))}")
                        Text("مرتجع: ${Money.format(disp(expired, DiaCoreContract.DISP_RETURNED) + disp(deleted, DiaCoreContract.DISP_RETURNED))}")
                        Text("خسارة: ${Money.format(disp(expired, DiaCoreContract.DISP_LOSS) + disp(deleted, DiaCoreContract.DISP_LOSS))}")
                        Text("غير محدد: ${expired.count { it.s("disposition") == DiaCoreContract.DISP_UNDECIDED } + deleted.count { it.s("disposition") == DiaCoreContract.DISP_UNDECIDED }} كرت (حدّدها من تطبيق الإدارة)", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    distributorFor?.let { b ->
        AlertDialog(
            onDismissRequest = { distributorFor = null },
            title = { Text("اعتماد الدفعة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${b.s("profileName")} • ${b.l("addedCount")} كرت")
                    OutlinedTextField(value = distributor, onValueChange = { distributor = it }, label = { Text("اسم الموزّع") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { decide(b, DiaCoreContract.ACC_APPROVED, distributor.trim()); distributorFor = null }) { Text("اعتماد") } },
            dismissButton = { TextButton(onClick = { distributorFor = null }) { Text("إلغاء") } }
        )
    }
}
