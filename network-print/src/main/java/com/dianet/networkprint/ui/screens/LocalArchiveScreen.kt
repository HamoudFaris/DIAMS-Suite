package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.*
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.pdf.PrintableVoucher
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun LocalArchiveScreen(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit,
    onGoPrint: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val deleted by coreRepo.db.batchAndVoucherDao().observeDeleted().collectAsState(initial = emptyList())
    val batches by coreRepo.db.batchAndVoucherDao().observeBatches().collectAsState(initial = emptyList())
    val sales by coreRepo.db.salesArchiveDao().observeAll().collectAsState(initial = emptyList())

    var tab by remember { mutableStateOf(0) }
    var selectedDelIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(deleted) { selectedDelIds = deleted.map { it.id }.toSet() }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط§ظ„ط£ط±ط´ظٹظپ ط§ظ„ظ…ط­ظ„ظٹ (Core Database)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }

        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("ط§ظ„ظ…ط­ط°ظˆظپط© (${deleted.size})") }, modifier = Modifier.weight(1f))
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("ط§ظ„ظ…ط·ط¨ظˆط¹ط© (${batches.size})") }, modifier = Modifier.weight(1f))
                FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("ط§ظ„ظ…ط¨ظٹط¹ط§طھ (${sales.size})") }, modifier = Modifier.weight(1f))
            }

            if (statusMsg != null) Text(statusMsg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)

            when (tab) {
                0 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = selectedDelIds.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    val targets = deleted.filter { selectedDelIds.contains(it.id) }
                                    sessionService.startForegroundOperation("ط¥ط±ط¬ط§ط¹ ${targets.size} ظƒط±طھ ظ„ظ„ط±ط§ظˆطھط±...")
                                    targets.groupBy { it.profileName }.forEach { (prof, items) ->
                                        routerRepo.addUmVouchersSequentially(
                                            customer = vm.currentCustomer,
                                            profileName = prof,
                                            vouchers = items.map { Triple(it.username, it.password, it.posName?.let { p -> "POS:$p" } ?: "") },
                                            sharedUsers = 1,
                                            bindOnFirstUse = false,
                                            isCancelled = { false },
                                            onStep = {}
                                        )
                                    }
                                    coreRepo.db.batchAndVoucherDao().markRestored(targets.map { it.id })
                                    vm.umUsers = routerRepo.fetchUmUsers()
                                    sessionService.releaseOperationLock()
                                    statusMsg = "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط© ط§ظ„ظ…طھط³ظ„ط³ظ„ط© ظˆط¥ط±ط¬ط§ط¹ ${targets.size} ظƒط±طھ ظ„ظ„ط±ط§ظˆطھط±"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                            modifier = Modifier.weight(1f)
                        ) { Text("ط¥ط¶ط§ظپط© ظ…طھط³ظ„ط³ظ„ط© ظ„ظ„ط±ط§ظˆطھط±", fontWeight = FontWeight.Bold) }

                        Button(
                            enabled = selectedDelIds.isNotEmpty(),
                            onClick = {
                                val targets = deleted.filter { selectedDelIds.contains(it.id) }
                                vm.pendingPrintVouchers = targets.map { PrintableVoucher(it.username, it.password, it.profileName, it.posName) }
                                vm.pendingPrintProfile = targets.first().profileName
                                vm.pendingPrintHasPos = targets.any { !it.posName.isNullOrBlank() }
                                onGoPrint()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Green),
                            modifier = Modifier.weight(1f)
                        ) { Text("ط·ط¨ط§ط¹ط© PDF", fontWeight = FontWeight.Bold) }
                    }

                    Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        LazyColumn {
                            item {
                                Row(Modifier.background(DiaColors.Navy).padding(8.dp)) {
                                    Text("طھط­ط¯ظٹط¯", color = Color.White, modifier = Modifier.width(44.dp))
                                    Text("#", color = Color.White, modifier = Modifier.width(32.dp))
                                    Text("ط§ظ„ظƒط±طھ", color = Color.White, modifier = Modifier.width(120.dp))
                                    Text("ط§ظ„ظپط¦ط©", color = Color.White, modifier = Modifier.width(70.dp))
                                    Text("ط§ظ„ط³ط¨ط¨", color = Color.White, modifier = Modifier.width(110.dp))
                                }
                            }
                            itemsIndexed(deleted) { idx, d ->
                                Row(Modifier.background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = selectedDelIds.contains(d.id), onCheckedChange = { ch ->
                                        selectedDelIds = if (ch) selectedDelIds + d.id else selectedDelIds - d.id
                                    }, modifier = Modifier.width(44.dp))
                                    Text("${idx + 1}", color = DiaColors.TextSecondary, modifier = Modifier.width(32.dp))
                                    Text(d.username, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.width(120.dp))
                                    Text(d.profileName, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(70.dp))
                                    Text(d.deleteReason, color = DiaColors.TextPrimary, modifier = Modifier.width(110.dp))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(batches) { idx, b ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${idx + 1}. ${b.pdfFileName}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                                        Text("ط§ظ„ظپط¦ط©: ${b.profileName} â€¢ ط§ظ„ط¹ط¯ط¯: ${b.cardCount} â€¢ ظ†ظ‚ط·ط©: ${b.posName ?: "ط¨ط¯ظˆظ†"}", fontSize = 12.sp, color = DiaColors.TextSecondary)
                                    }
                                    Button(onClick = {
                                        scope.launch {
                                            val list = coreRepo.db.batchAndVoucherDao().getVouchersByBatch(b.id)
                                            vm.pendingPrintVouchers = list.map { PrintableVoucher(it.username, it.password, it.profileName, it.posName) }
                                            vm.pendingPrintProfile = b.profileName
                                            vm.pendingPrintPrefix = b.prefix
                                            vm.pendingPrintHasPos = !b.posName.isNullOrBlank()
                                            onGoPrint()
                                        }
                                    }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Green)) { Text("ط·ط¨ط§ط¹ط©") }
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(sales) { idx, s ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("${idx + 1}. طھط§ط±ظٹط®: ${s.dateKey}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                                        Text("ط§ظ„ظƒط±ظˆطھ: ${s.uniqueCardsCount} â€¢ ط§ظ„ط§ط³طھظ‡ظ„ط§ظƒ: ${RouterOsTimeParser.formatBytes(s.totalDownloadBytes + s.totalUploadBytes)}", color = DiaColors.TextSecondary)
                                    }
                                    Text("${s.totalRevenue.toInt()} ط±ظٹط§ظ„", fontWeight = FontWeight.ExtraBold, color = DiaColors.Green)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}