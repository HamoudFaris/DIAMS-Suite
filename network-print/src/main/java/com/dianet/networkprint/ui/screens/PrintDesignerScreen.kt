package com.dianet.networkprint.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.PrintTemplateEntity
import com.dianet.networkprint.pdf.PrintableCard
import com.dianet.networkprint.pdf.VoucherPdfGenerator
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String, onChange: (Float) -> Unit) {
    androidx.compose.foundation.layout.Column {
        Text("$label: ${String.format(Locale.US, "%.1f", value)} $unit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun PrintDesignerScreen(rt: DiaRuntime, batchId: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val templates by rt.repo.observeTemplates().collectAsState(initial = emptyList())

    var t by remember { mutableStateOf(PrintTemplateEntity(templateName = "قالب جديد", linkedProfileName = "")) }
    var cards by remember { mutableStateOf<List<PrintableCard>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var previewError by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var lastPdf by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(batchId) {
        if (batchId > 0) {
            val b = rt.repo.batch(batchId)
            title = b?.let { "${it.profileName} • ${it.addedCount} كرت" }.orEmpty()
            cards = rt.repo.cards(batchId).filter { it.status == DiaCoreContract.CARD_ADDED }
                .map { PrintableCard(it.username, it.password, b?.posName) }
        } else {
            title = if (rt.adhocPrintCards.isEmpty()) "تصميم القالب" else "كروت محددة (${rt.adhocPrintCards.size})"
            cards = rt.adhocPrintCards.map { PrintableCard(it.first, it.second, null) }
        }
    }

    val sample = remember(cards) { cards.firstOrNull() ?: PrintableCard("12345678", "12345678", "نقطة البيع") }
    LaunchedEffect(t, sample) {
        try {
            val bmp = withContext(Dispatchers.Default) { VoucherPdfGenerator.previewBitmap(ctx, sample, t) }
            preview = bmp; previewError = ""
        } catch (e: Throwable) { previewError = e.message ?: "تعذر عرض المعاينة" }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            t = t.copy(backgroundImageUri = uri.toString())
        }
    }

    ScrollFrame(if (title.isBlank()) "الطباعة" else "الطباعة: $title", onBack) {
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)
        if (info.isNotEmpty()) Banner(info, Tone.OK)

        SectionCard {
            Text("معاينة الكرت (نفس الرسم المستخدم في PDF)", fontWeight = FontWeight.ExtraBold)
            preview?.let { Image(it.asImageBitmap(), contentDescription = "preview", modifier = Modifier.fillMaxWidth()) }
            if (previewError.isNotEmpty()) Banner(previewError, Tone.WARN)
            val l = try { VoucherPdfGenerator.layout(t) } catch (e: Exception) { null }
            if (l != null) {
                Text("مقاس الكرت: ${String.format(Locale.US, "%.1f", l.cardW * 25.4f / 72f)} × ${String.format(Locale.US, "%.1f", l.cardH * 25.4f / 72f)} مم  •  ${VoucherPdfGenerator.cardsPerPage(t)} كرت في الصفحة", fontSize = 12.sp)
                if (t.showQrCode) {
                    val modules = VoucherPdfGenerator.qrModules(VoucherPdfGenerator.qrContent(t, sample.username))
                    val effMm = VoucherPdfGenerator.qrSizePt(t, l) * 25.4f / 72f
                    val modMm = if (modules > 0) effMm / modules else 0f
                    Text("QR: ${String.format(Locale.US, "%.1f", effMm)} مم  •  $modules وحدة  •  الوحدة ${String.format(Locale.US, "%.2f", modMm)} مم", fontSize = 12.sp)
                    if (effMm < t.qrSizeMm - 0.05f) Banner("الكرت أصغر من حجم الـQR المطلوب، فتم تصغيره ليتسع داخل الكرت.", Tone.WARN)
                    if (modMm in 0.01f..0.30f) Banner("وحدات الـQR صغيرة جداً وقد لا يقرؤها الهاتف. كبّر حجم الـQR أو قصّر الرابط.", Tone.WARN)
                }
            } else Banner("الأعمدة/الصفوف/الهوامش تعطي كرتاً صغيراً جداً.", Tone.ERROR)
        }

        SectionCard {
            Text("القوالب", fontWeight = FontWeight.ExtraBold)
            DropdownField("تحميل قالب", templates.map { it.templateName }, t.templateName, { n -> templates.firstOrNull { it.templateName == n }?.let { t = it } }, Modifier.fillMaxWidth())
            Field(t.templateName, { t = t.copy(templateName = it) }, "اسم القالب", Modifier.fillMaxWidth())
            SecondaryButton("حفظ القالب", Modifier.fillMaxWidth()) {
                scope.launchSafe({ error = it }) {
                    val existing = templates.firstOrNull { it.templateName == t.templateName }
                    val id = rt.repo.saveTemplate(t.copy(id = existing?.id ?: 0))
                    if (existing == null) t = t.copy(id = id)
                    info = "حُفظ القالب «${t.templateName}»"
                }
            }
        }

        SectionCard {
            Text("تخطيط الصفحة", fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(t.columns.toString(), { v -> v.toIntOrNull()?.let { t = t.copy(columns = it.coerceIn(1, 12)) } }, "الأعمدة", Modifier.weight(1f), number = true)
                Field(t.rows.toString(), { v -> v.toIntOrNull()?.let { t = t.copy(rows = it.coerceIn(1, 40)) } }, "الصفوف", Modifier.weight(1f), number = true)
            }
            SliderRow("الهامش الخارجي", t.outerMarginMm, 0f..15f, "مم") { t = t.copy(outerMarginMm = it) }
            SliderRow("الفراغ الأفقي بين الكروت", t.horizontalGapMm, 0f..10f, "مم") { t = t.copy(horizontalGapMm = it) }
            SliderRow("الفراغ العمودي بين الكروت", t.verticalGapMm, 0f..10f, "مم") { t = t.copy(verticalGapMm = it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton("اختيار صورة خلفية الكرت", Modifier.weight(1f)) { picker.launch(arrayOf("image/*")) }
                if (t.backgroundImageUri != null) SecondaryButton("إزالة", Modifier.padding(start = 8.dp)) { t = t.copy(backgroundImageUri = null) }
            }
        }

        SectionCard {
            Text("النصوص", fontWeight = FontWeight.ExtraBold)
            SliderRow("حجم الخط", t.fontSizeSp, 4f..20f, "pt") { t = t.copy(fontSizeSp = it) }
            Field(t.textColorHex, { t = t.copy(textColorHex = it.trim()) }, "لون النص (مثال #0F172A)", Modifier.fillMaxWidth())
            SliderRow("اسم المستخدم: أفقي", t.userOffsetXPercent, 0f..100f, "%") { t = t.copy(userOffsetXPercent = it) }
            SliderRow("اسم المستخدم: عمودي", t.userOffsetYPercent, 0f..100f, "%") { t = t.copy(userOffsetYPercent = it) }
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(t.showPassword, { t = t.copy(showPassword = it) }); Text("  إظهار كلمة المرور") }
            if (t.showPassword) {
                SliderRow("كلمة المرور: أفقي", t.passOffsetXPercent, 0f..100f, "%") { t = t.copy(passOffsetXPercent = it) }
                SliderRow("كلمة المرور: عمودي", t.passOffsetYPercent, 0f..100f, "%") { t = t.copy(passOffsetYPercent = it) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(t.showPosName, { t = t.copy(showPosName = it) }); Text("  إظهار نقطة البيع") }
            if (t.showPosName) {
                SliderRow("نقطة البيع: أفقي", t.posOffsetXPercent, 0f..100f, "%") { t = t.copy(posOffsetXPercent = it) }
                SliderRow("نقطة البيع: عمودي", t.posOffsetYPercent, 0f..100f, "%") { t = t.copy(posOffsetYPercent = it) }
            }
        }

        SectionCard {
            Text("رمز QR (قابل للتحكم في الحجم والمكان)", fontWeight = FontWeight.ExtraBold)
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(t.showQrCode, { t = t.copy(showQrCode = it) }); Text("  إظهار QR") }
            if (t.showQrCode) {
                SliderRow("حجم الـQR", t.qrSizeMm, 6f..30f, "مم") { t = t.copy(qrSizeMm = it) }
                SliderRow("مكان الـQR: أفقي", t.qrOffsetXPercent, 0f..100f, "%") { t = t.copy(qrOffsetXPercent = it) }
                SliderRow("مكان الـQR: عمودي", t.qrOffsetYPercent, 0f..100f, "%") { t = t.copy(qrOffsetYPercent = it) }
                Field(t.qrBaseUrl, { t = t.copy(qrBaseUrl = it.trim()) }, "رابط الـQR (يُضاف إليه اسم المستخدم)", Modifier.fillMaxWidth())
            }
        }

        SectionCard {
            Text("إنشاء ملف PDF", fontWeight = FontWeight.ExtraBold)
            Text(if (cards.isEmpty()) "لا توجد كروت للطباعة هنا. افتح الطباعة من دفعة أو من إدارة الكروت." else "${cards.size} كرت جاهز للطباعة.", fontSize = 13.sp)
            PrimaryButton(if (busy) "جارٍ إنشاء الملف…" else "إنشاء PDF (${cards.size})", Modifier.fillMaxWidth(), enabled = cards.isNotEmpty() && !busy) {
                busy = true; error = ""; info = ""
                scope.launchSafe({ error = it; busy = false }) {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val name = "diams_${stamp}_${if (batchId > 0) "b$batchId" else "sel"}_${cards.size}.pdf"
                    val file = File(File(ctx.filesDir, "vouchers_pdf"), name)
                    val toPrint = cards
                    val tpl = t
                    withContext(Dispatchers.Default) { VoucherPdfGenerator.generate(ctx, toPrint, tpl, file) }
                    rt.repo.recordPrint(if (batchId > 0) batchId else null, name, file.absolutePath, toPrint.size, tpl.templateName,
                        if (batchId > 0) "BATCH" else "SELECTION")
                    lastPdf = file
                    info = "تم إنشاء $name وحُفظ في سجل الطباعة."
                    busy = false
                }
            }
            lastPdf?.let { f ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("فتح", Modifier.weight(1f)) { openPdf(ctx, f, false) }
                    SecondaryButton("مشاركة", Modifier.weight(1f)) { openPdf(ctx, f, true) }
                }
            }
        }
    }
}

fun openPdf(ctx: android.content.Context, f: File, share: Boolean) {
    try {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val i = Intent(if (share) Intent.ACTION_SEND else Intent.ACTION_VIEW)
        if (share) i.putExtra(Intent.EXTRA_STREAM, uri).setType("application/pdf") else i.setDataAndType(uri, "application/pdf")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(if (share) Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else i)
    } catch (e: Exception) { /* no PDF viewer installed */ }
}
