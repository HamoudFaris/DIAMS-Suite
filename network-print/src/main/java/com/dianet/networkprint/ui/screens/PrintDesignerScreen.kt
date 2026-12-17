package com.dianet.networkprint.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.dianet.core.db.*
import com.dianet.networkprint.pdf.PrintableVoucher
import com.dianet.networkprint.pdf.VoucherPdfGenerator
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PrintDesignerScreen(
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val templates by coreRepo.db.printTemplateDao().observeAll().collectAsState(initial = emptyList())

    var selectedTplId by remember { mutableStateOf(0L) }
    var templateName by remember { mutableStateOf("ظ‚ط§ظ„ط¨ ${vm.pendingPrintProfile}") }
    var linkedProfile by remember { mutableStateOf(vm.pendingPrintProfile) }
    var colsText by remember { mutableStateOf("4") }
    var rowsText by remember { mutableStateOf("18") }
    var outerMargin by remember { mutableStateOf(2.0f) }
    var gapX by remember { mutableStateOf(1.0f) }
    var gapY by remember { mutableStateOf(1.0f) }
    var fontSize by remember { mutableStateOf(12.0f) }
    var userX by remember { mutableStateOf(12f) }
    var userY by remember { mutableStateOf(48f) }
    var showPassword by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(true) }
    var showPos by remember { mutableStateOf(vm.pendingPrintHasPos) }
    var qrBaseUrl by remember { mutableStateOf("http://d.net/login?username=") }
    var bgUri by remember { mutableStateOf<String?>(null) }

    var sampleVouchers by remember {
        mutableStateOf(
            vm.pendingPrintVouchers.ifEmpty {
                List(12) { i -> PrintableVoucher("C1084920$i", "C1084920$i", linkedProfile, if (vm.pendingPrintHasPos) "ظ†ظ‚ط·ط© طھط¬ط±ظٹط¨ظٹط©" else null) }
            }
        )
    }

    val dateStr = remember { SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date()) }
    var pdfName by remember(linkedProfile, sampleVouchers.size, vm.pendingPrintPrefix) {
        mutableStateOf(VoucherPdfGenerator.generateDefaultPdfName(linkedProfile, sampleVouchers.size, vm.pendingPrintPrefix, dateStr))
    }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            bgUri = uri.toString()
        }
    }

    fun currentTemplateEntity(idOverride: Long = selectedTplId) = PrintTemplateEntity(
        id = idOverride,
        templateName = templateName.trim().ifBlank { "ظ‚ط§ظ„ط¨ $linkedProfile" },
        linkedProfileName = linkedProfile,
        defaultCardCount = ((colsText.toIntOrNull() ?: 4) * (rowsText.toIntOrNull() ?: 18)),
        columns = (colsText.toIntOrNull() ?: 4).coerceAtLeast(1),
        rows = (rowsText.toIntOrNull() ?: 18).coerceAtLeast(1),
        outerMarginMm = outerMargin,
        horizontalGapMm = gapX,
        verticalGapMm = gapY,
        fontSizeSp = fontSize,
        userOffsetXPercent = userX,
        userOffsetYPercent = userY,
        showPassword = showPassword,
        showQrCode = showQr,
        showPosName = vm.pendingPrintHasPos && showPos,
        qrBaseUrl = qrBaseUrl,
        backgroundImageUri = bgUri
    )

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط·ط¨ط§ط¹ط© ظˆط§ظ„ظ…ط¹ط§ظٹظ†ط© (A4)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (templates.isNotEmpty()) {
                        var exp by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { exp = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("ط§ظ„ظ‚ط§ظ„ط¨ ط§ظ„ظ…ط­ظپظˆط¸: $templateName", fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                        }
                        DropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                            templates.forEach { t ->
                                DropdownMenuItem(text = { Text("${t.templateName} (${t.linkedProfileName})") }, onClick = {
                                    selectedTplId = t.id; templateName = t.templateName; linkedProfile = t.linkedProfileName
                                    colsText = t.columns.toString(); rowsText = t.rows.toString()
                                    outerMargin = t.outerMarginMm; gapX = t.horizontalGapMm; gapY = t.verticalGapMm
                                    fontSize = t.fontSizeSp; userX = t.userOffsetXPercent; userY = t.userOffsetYPercent
                                    showPassword = t.showPassword; showQr = t.showQrCode; showPos = t.showPosName
                                    qrBaseUrl = t.qrBaseUrl; bgUri = t.backgroundImageUri; exp = false
                                })
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(templateName, { templateName = it }, label = { Text("ط§ط³ظ… ط§ظ„ظ‚ط§ظ„ط¨") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(linkedProfile, { linkedProfile = it }, label = { Text("ط§ظ„ظپط¦ط© ط§ظ„ظ…ط±طھط¨ط·ط©") }, modifier = Modifier.weight(0.8f), singleLine = true)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(colsText, { colsText = it.filter(Char::isDigit) }, label = { Text("ط§ظ„ط£ط¹ظ…ط¯ط©") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(rowsText, { rowsText = it.filter(Char::isDigit) }, label = { Text("ط§ظ„طµظپظˆظپ") }, modifier = Modifier.weight(1f), singleLine = true)
                    }

                    Text("ط§ظ„ظ‡ط§ظ…ط´ ط§ظ„ط®ط§ط±ط¬ظٹ: ${"%.1f".format(outerMargin)} mm", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                    Slider(value = outerMargin, onValueChange = { outerMargin = it }, valueRange = 0f..15f)
                    Text("ط§ظ„ظ…ط³ط§ظپط© ط§ظ„ط£ظپظ‚ظٹط©: ${"%.1f".format(gapX)} mm | ط§ظ„ط±ط£ط³ظٹط©: ${"%.1f".format(gapY)} mm", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                    Slider(value = gapX, onValueChange = { gapX = it }, valueRange = 0f..12f)
                    Slider(value = gapY, onValueChange = { gapY = it }, valueRange = 0f..12f)

                    Text("ط­ط¬ظ… ط§ظ„ط®ط·: ${fontSize.toInt()} | X: ${userX.toInt()}% | Y: ${userY.toInt()}%", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                    Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 6f..24f)
                    Slider(value = userX, onValueChange = { userX = it }, valueRange = 2f..70f)
                    Slider(value = userY, onValueChange = { userY = it }, valueRange = 10f..85f)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showQr, { showQr = it }); Text("QR Code", fontWeight = FontWeight.Bold) }
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showPassword, { showPassword = it }); Text("ظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±", fontWeight = FontWeight.Bold) }
                        if (vm.pendingPrintHasPos) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showPos, { showPos = it }); Text("ظ†ظ‚ط·ط© ط§ظ„ط¨ظٹط¹", fontWeight = FontWeight.Bold) }
                        }
                    }

                    OutlinedTextField(qrBaseUrl, { qrBaseUrl = it }, label = { Text("ط¨ط¯ط§ظٹط© ط±ط§ط¨ط· QR Code") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { imagePicker.launch(arrayOf("image/*")) }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy), modifier = Modifier.weight(1f)) {
                            Text("ط§ط®طھظٹط§ط± ط®ظ„ظپظٹط©", fontWeight = FontWeight.Bold)
                        }
                        Button(onClick = {
                            sampleVouchers = List(16) { PrintableVoucher("C10${100000 + it * 137}", "C10${100000 + it * 137}", linkedProfile, null) }
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)), modifier = Modifier.weight(1f)) {
                            Text("ط£ط±ظ‚ط§ظ… طھط¬ط±ظٹط¨ظٹط©", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                selectedTplId = coreRepo.db.printTemplateDao().upsert(currentTemplateEntity())
                                statusMsg = "طھظ… ط­ظپط¸ ط§ظ„ظ‚ط§ظ„ط¨ ط¨ظ†ط¬ط§ط­"
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Green), modifier = Modifier.weight(1f)) {
                            Text("ط­ظپط¸ ط§ظ„ظ‚ط§ظ„ط¨", fontWeight = FontWeight.Bold)
                        }
                        if (selectedTplId > 0L) {
                            Button(onClick = {
                                scope.launch {
                                    coreRepo.db.printTemplateDao().deleteById(selectedTplId)
                                    selectedTplId = 0L; statusMsg = "طھظ… ط­ط°ظپ ط§ظ„ظ‚ط§ظ„ط¨"
                                }
                            }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Red)) { Text("ط­ط°ظپ") }
                        }
                    }
                }
            }

            val cols = (colsText.toIntOrNull() ?: 4).coerceIn(1, 8)
            val previewRows = (rowsText.toIntOrNull() ?: 4).coerceIn(1, 6)
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(10.dp)) {
                    Text("ظ…ط¹ط§ظٹظ†ط© ظˆط±ظ‚ط© A4 (${cols} أ— ${rowsText} â€¢ ط§ظ„ط®ظ„ظپظٹط© ظ…ط¹ط²ظˆظ„ط© ط¹ظ† ط§ظ„ظ†طµ)", fontWeight = FontWeight.Bold, color = DiaColors.Navy, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth().aspectRatio(210f / 297f).border(1.dp, Color.Gray).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(previewRows) { r ->
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                repeat(cols) { c ->
                                    val v = sampleVouchers[(r * cols + c) % sampleVouchers.size]
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF3B0764), RoundedCornerShape(3.dp)).padding(3.dp)) {
                                        Text(v.username, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp, modifier = Modifier.align(Alignment.Center))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(pdfName, { pdfName = it }, label = { Text("ط§ط³ظ… ظ…ظ„ظپ PDF (ظ‚ط§ط¨ظ„ ظ„ظ„طھط¹ط¯ظٹظ„)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    if (statusMsg != null) Text(statusMsg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            scope.launch {
                                val tpl = currentTemplateEntity()
                                val file = VoucherPdfGenerator.buildPdfFile(context, pdfName, tpl, sampleVouchers, vm.pendingPrintHasPos)
                                val profilePrice = vm.umProfiles.firstOrNull { it.name == linkedProfile }?.price ?: 0.0
                                if (vm.pendingPrintVouchers.isNotEmpty()) {
                                    coreRepo.savePrintedBatch(
                                        VoucherBatchEntity(
                                            profileName = linkedProfile,
                                            profilePrice = profilePrice,
                                            cardCount = sampleVouchers.size,
                                            prefix = vm.pendingPrintPrefix,
                                            posName = sampleVouchers.firstOrNull()?.posName,
                                            pdfFileName = file.name,
                                            pdfLocalPath = file.absolutePath
                                        ),
                                        sampleVouchers.map { PrintedVoucherEntity(batchId = 0, username = it.username, password = it.password, profileName = it.profileName, posName = it.posName) }
                                    )
                                }
                                statusMsg = "طھظ… ط¥ظ†ط´ط§ط، PDF ظˆط­ظپط¸ ط§ظ„ط¯ظپط¹ط© ظپظٹ ط§ظ„ط£ط±ط´ظٹظپ ط§ظ„ظ…ط­ظ„ظٹ"
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/pdf")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(viewIntent) }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("ط¥ظ†ط´ط§ط، ظˆط­ظپط¸ PDF ظˆظ…ط¹ط§ظٹظ†طھظ‡", fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}