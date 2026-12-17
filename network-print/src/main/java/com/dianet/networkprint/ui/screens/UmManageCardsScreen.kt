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
fun UmManageCardsScreen(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit,
    onGoPrint: () -> Unit,
    onGoAdd: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var statusTab by remember { mutableStateOf("ط§ظ„ظƒظ„") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf("ALL") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    val filtered = remember(vm.umUsers, statusTab, searchQuery, selectedProfile) {
        vm.umUsers.filter { u ->
            val stOk = when (statusTab) {
                "ط§ظ„ظ…ط³طھط®ط¯ظ…ط©" -> u.isUsedOrActive
                "ط؛ظٹط± ط§ظ„ظ…ط³طھط®ط¯ظ…ط©" -> u.isUnused
                else -> true
            }
            val profOk = selectedProfile == "ALL" || u.actualProfile == selectedProfile
            val qOk = searchQuery.isBlank() || u.username.contains(searchQuery.trim(), ignoreCase = true)
            stOk && profOk && qOk
        }
    }

    LaunchedEffect(filtered) { selectedIds = filtered.map { it.id }.toSet() }

    Box(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ط¥ط¯ط§ط±ط© ط§ظ„ظƒط±ظˆطھ (${filtered.size})", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
            }

            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ط§ظ„ظƒظ„", "ط§ظ„ظ…ط³طھط®ط¯ظ…ط©", "ط؛ظٹط± ط§ظ„ظ…ط³طھط®ط¯ظ…ط©").forEach { t ->
                        FilterChip(selected = statusTab == t, onClick = { statusTab = t }, label = { Text(t, fontWeight = FontWeight.Bold) }, modifier = Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(searchQuery, { searchQuery = it }, label = { Text("ط¨ط­ط« ط¨ط§ظ„ط±ظ‚ظ… ط£ظˆ ط§ظ„ط¨ط§ط¯ط¦ط©") }, modifier = Modifier.weight(1.2f), singleLine = true)
                    var exp by remember { mutableStateOf(false) }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { exp = true }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text(if (selectedProfile == "ALL") "ظƒظ„ ط§ظ„ظپط¦ط§طھ" else selectedProfile, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                        }
                        DropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                            DropdownMenuItem(text = { Text("ظƒظ„ ط§ظ„ظپط¦ط§طھ") }, onClick = { selectedProfile = "ALL"; exp = false })
                            vm.umProfiles.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { selectedProfile = p.name; exp = false }) }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                val targets = filtered.filter { selectedIds.contains(it.id) }
                                sessionService.startForegroundOperation("ط­ط°ظپ ${targets.size} ظƒط±طھ...")
                                val removed = routerRepo.removeUmUsersSequentially(targets.map { it.id }, { false }) { _, _ -> }
                                coreRepo.archiveDeletedVouchers(targets.take(removed).map {
                                    DeletedVoucherEntity(username = it.username, password = it.password, profileName = it.actualProfile, profilePrice = 0.0, posName = null, deleteReason = "MANUAL_CLEANUP")
                                })
                                vm.umUsers = routerRepo.fetchUmUsers()
                                sessionService.releaseOperationLock()
                                statusNote = "طھظ… ط­ط°ظپ $removed ظƒط±طھ ظˆط£ط±ط´ظپطھظ‡ط§"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Red),
                        modifier = Modifier.weight(1f)
                    ) { Text("ط­ط°ظپ", fontWeight = FontWeight.Bold) }

                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = filtered.filter { selectedIds.contains(it.id) }
                            vm.pendingPrintVouchers = chosen.map {
                                val pos = it.comment.removePrefix("POS:").takeIf { _ -> it.comment.startsWith("POS:") }
                                PrintableVoucher(it.username, it.password, it.actualProfile, pos)
                            }
                            vm.pendingPrintProfile = if (selectedProfile != "ALL") selectedProfile else chosen.firstOrNull()?.actualProfile ?: "200"
                            vm.pendingPrintPrefix = searchQuery.trim()
                            vm.pendingPrintHasPos = chosen.any { it.comment.startsWith("POS:") }
                            onGoPrint()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Green),
                        modifier = Modifier.weight(1f)
                    ) { Text("ط·ط¨ط§ط¹ط© PDF", fontWeight = FontWeight.Bold) }

                    Button(onClick = {
                        vm.preselectedAddProfile = selectedProfile.takeIf { it != "ALL" }
                        onGoAdd()
                    }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy), modifier = Modifier.weight(1f)) {
                        Text("ط¥ط¶ط§ظپط©", fontWeight = FontWeight.Bold)
                    }
                }

                if (statusNote != null) Text(statusNote!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)

                Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    LazyColumn(state = listState) {
                        item {
                            Row(Modifier.background(DiaColors.Navy).padding(8.dp)) {
                                Text("طھط­ط¯ظٹط¯", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                                Text("#", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                Text("ط±ظ‚ظ… ط§ظ„ظƒط±طھ", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
                                Text("ط§ظ„ظپط¦ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                                Text("ط§ظ„ط§ط³طھط®ط¯ط§ظ…", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp))
                                Text("ط§ظ„طھط¹ظ„ظٹظ‚/POS", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                            }
                        }
                        itemsIndexed(filtered) { idx, u ->
                            Row(Modifier.background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = selectedIds.contains(u.id), onCheckedChange = { ch ->
                                    selectedIds = if (ch) selectedIds + u.id else selectedIds - u.id
                                }, modifier = Modifier.width(44.dp))
                                Text("${idx + 1}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary, modifier = Modifier.width(34.dp))
                                Text(u.username, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.width(120.dp))
                                Text(u.actualProfile.ifBlank { "-" }, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(70.dp))
                                Text(RouterOsTimeParser.formatBytes(u.downloadUsed + u.uploadUsed), fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.width(90.dp))
                                Text(u.comment.ifBlank { "-" }, fontWeight = FontWeight.SemiBold, color = DiaColors.TextSecondary, modifier = Modifier.width(110.dp))
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }, containerColor = DiaColors.Navy) { Text("â–²", color = Color.White) }
            SmallFloatingActionButton(onClick = { scope.launch { if (filtered.isNotEmpty()) listState.animateScrollToItem(filtered.size) } }, containerColor = DiaColors.Navy) { Text("â–¼", color = Color.White) }
        }
    }
}