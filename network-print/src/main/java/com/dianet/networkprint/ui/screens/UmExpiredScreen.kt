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
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

enum class ExpiredCategory(val title: String) {
    VALIDITY("ظ…ظ†طھظ‡ظٹط© ط§ظ„طµظ„ط§ط­ظٹط©"),
    DATA("ظ…ظ†طھظ‡ظٹط© ط§ظ„طھط­ظ…ظٹظ„"),
    TIME("ظ…ظ†طھظ‡ظٹط© ط§ظ„ظˆظ‚طھ")
}

@Composable
fun UmExpiredScreen(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var cat by remember { mutableStateOf(ExpiredCategory.VALIDITY) }
    var selectedProfile by remember { mutableStateOf("ALL") }
    var checkedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleting by remember { mutableStateOf(false) }
    var cancelDel by remember { mutableStateOf(false) }
    var confirmDialog by remember { mutableStateOf(false) }
    var resultReport by remember { mutableStateOf<String?>(null) }

    val profileMap = remember(vm.umProfiles) { vm.umProfiles.associateBy { it.name } }

    val filtered = remember(vm.umUsers, cat, selectedProfile, profileMap) {
        vm.umUsers.filter { u ->
            val p = profileMap[u.actualProfile]
            val matchesCat = when (cat) {
                ExpiredCategory.VALIDITY -> u.actualProfile.isBlank() && u.isUsedOrActive
                ExpiredCategory.DATA -> {
                    val limit = p?.transferLimitBytes ?: 0L
                    limit > 0L && (u.downloadUsed + u.uploadUsed) >= limit
                }
                ExpiredCategory.TIME -> {
                    val secLimit = RouterOsTimeParser.parseDurationSeconds(p?.uptimeLimit)
                    secLimit > 0L && u.uptimeUsedSec >= secLimit
                }
            }
            val matchesProf = selectedProfile == "ALL" || u.actualProfile == selectedProfile
            matchesCat && matchesProf
        }
    }

    LaunchedEffect(filtered) { checkedIds = filtered.map { it.id }.toSet() }

    Box(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ط­ط°ظپ ط§ظ„ظƒط±ظˆطھ ط§ظ„ظ…ظ†طھظ‡ظٹط©", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
            }

            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExpiredCategory.entries.forEach { c ->
                        FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.title, fontSize = 11.sp, fontWeight = FontWeight.Bold) }, modifier = Modifier.weight(1f))
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    var exp by remember { mutableStateOf(false) }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { exp = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (selectedProfile == "ALL") "ط¬ظ…ظٹط¹ ط§ظ„ط¨ط§ظ‚ط§طھ (ط§ظ„ظƒظ„)" else "ط¨ط§ظ‚ط©: $selectedProfile", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                        }
                        DropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                            DropdownMenuItem(text = { Text("ط¬ظ…ظٹط¹ ط§ظ„ط¨ط§ظ‚ط§طھ (ط§ظ„ظƒظ„)") }, onClick = { selectedProfile = "ALL"; exp = false })
                            vm.umProfiles.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { selectedProfile = p.name; exp = false }) }
                        }
                    }
                    Button(onClick = {
                        checkedIds = if (checkedIds.size == filtered.size) emptySet() else filtered.map { it.id }.toSet()
                    }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy)) {
                        Text("طھط­ط¯ظٹط¯ ط§ظ„ظƒظ„", fontWeight = FontWeight.Bold)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2))) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("ط§ظ„ظ…ط­ط¯ط¯ ظ„ظ„ط­ط°ظپ: ${checkedIds.size} ظ…ظ† ${filtered.size}", fontWeight = FontWeight.ExtraBold, color = DiaColors.Red, fontSize = 14.sp)
                            if (resultReport != null) Text(resultReport!!, fontWeight = FontWeight.Bold, color = DiaColors.Navy, fontSize = 12.sp)
                        }
                        if (deleting) {
                            Button(onClick = { cancelDel = true }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy)) { Text("ط¥ظٹظ‚ط§ظپ") }
                        } else {
                            Button(enabled = checkedIds.isNotEmpty(), onClick = { confirmDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Red)) {
                                Text("ط­ط°ظپ ط§ظ„ظ…ط­ط¯ط¯", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    LazyColumn(state = listState) {
                        item {
                            Row(Modifier.background(DiaColors.Navy).padding(8.dp)) {
                                Text("طھط­ط¯ظٹط¯", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                                Text("#", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                Text("ط±ظ‚ظ… ط§ظ„ظƒط±طھ", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
                                Text("ط§ظ„ط¨ط§ظ‚ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                                Text("ط§ظ„ط§ط³طھط®ط¯ط§ظ…", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(95.dp))
                            }
                        }
                        itemsIndexed(filtered) { idx, u ->
                            val isChecked = checkedIds.contains(u.id)
                            Row(Modifier.background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isChecked, onCheckedChange = { ch ->
                                    checkedIds = if (ch) checkedIds + u.id else checkedIds - u.id
                                }, modifier = Modifier.width(46.dp))
                                Text("${idx + 1}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary, modifier = Modifier.width(34.dp))
                                Text(u.username, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.width(120.dp))
                                Text(u.actualProfile.ifBlank { "ظ…ظ†طھظ‡ظٹ" }, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(80.dp))
                                Text(RouterOsTimeParser.formatBytes(u.downloadUsed + u.uploadUsed), fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.width(95.dp))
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

    if (confirmDialog) {
        AlertDialog(
            onDismissRequest = { confirmDialog = false },
            title = { Text("طھط£ظƒظٹط¯ ط­ط°ظپ ط§ظ„ظƒط±ظˆطھ ط§ظ„ظ…ظ†طھظ‡ظٹط©", fontWeight = FontWeight.Bold) },
            text = { Text("ط³ظٹطھظ… ط­ط°ظپ ${checkedIds.size} ظƒط±طھ ظ…ظ† ط§ظ„ط³ظٹط±ظپط± ظˆط£ط±ط´ظپطھظ‡ط§ ظ…ط­ظ„ظٹط§ظ‹ ظپظٹ Core Database.") },
            confirmButton = {
                Button(onClick = {
                    confirmDialog = false
                    scope.launch {
                        deleting = true; cancelDel = false
                        val toDelete = filtered.filter { checkedIds.contains(it.id) }
                        sessionService.startForegroundOperation("ط­ط°ظپ ${toDelete.size} ظƒط±طھ ظ…ظ†طھظ‡ظٹ...")
                        val deletedList = mutableListOf<DeletedVoucherEntity>()
                        val removedCount = routerRepo.removeUmUsersSequentially(
                            ids = toDelete.map { it.id },
                            isCancelled = { cancelDel },
                            onRemoved = { done, total ->
                                val item = toDelete[done - 1]
                                deletedList.add(
                                    DeletedVoucherEntity(
                                        username = item.username,
                                        password = item.password,
                                        profileName = item.actualProfile,
                                        profilePrice = profileMap[item.actualProfile]?.price ?: 0.0,
                                        posName = item.comment.removePrefix("POS:").takeIf { item.comment.startsWith("POS:") },
                                        deleteReason = cat.name
                                    )
                                )
                                resultReport = "طھظ… ط­ط°ظپ: $done | ط§ظ„ظ…طھط¨ظ‚ظٹ: ${total - done}"
                                sessionService.updateNotification(resultReport!!)
                            }
                        )
                        if (deletedList.isNotEmpty()) coreRepo.archiveDeletedVouchers(deletedList)
                        vm.umUsers = routerRepo.fetchUmUsers()
                        resultReport = "ط§ظƒطھظ…ظ„/طھظˆظ‚ظپ â€” ط­ظڈط°ظپ: $removedCount | ط§ظ„ظ…طھط¨ظ‚ظٹ: ${toDelete.size - removedCount}"
                        sessionService.releaseOperationLock()
                        deleting = false
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Red)) { Text("طھط£ظƒظٹط¯ ط§ظ„ط­ط°ظپ") }
            },
            dismissButton = { TextButton(onClick = { confirmDialog = false }) { Text("ط¥ظ„ط؛ط§ط،") } }
        )
    }
}