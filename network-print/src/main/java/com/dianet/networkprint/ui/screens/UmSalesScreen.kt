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
import com.dianet.core.db.CoreRepository
import com.dianet.core.db.DailySalesArchiveEntity
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class CardSaleSummary(
    val username: String,
    val profile: String,
    val price: Double,
    val firstUseMillis: Long,
    val firstUseDateStr: String,
    val port: String,
    val sessionCount: Int,
    val totalDownload: Long,
    val totalUpload: Long
)

@Composable
fun UmSalesScreen(
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    var fromDate by remember { mutableStateOf(today) }
    var toDate by remember { mutableStateOf(today) }
    var portFilter by remember { mutableStateOf("ALL") }
    var profileFilter by remember { mutableStateOf("ALL") }
    var sessions by remember { mutableStateOf<List<UmSessionModel>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    val userMap = remember(vm.umUsers) { vm.umUsers.associateBy { it.username } }
    val profMap = remember(vm.umProfiles) { vm.umProfiles.associateBy { it.name } }

    val summaries = remember(sessions, fromDate, toDate, portFilter, profileFilter, userMap, profMap) {
        val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outDf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        val fromMs = df.parse(fromDate)?.time ?: 0L
        val toMs = (df.parse(toDate)?.time ?: Long.MAX_VALUE) + 86_399_999L

        sessions.groupBy { it.username }.values.mapNotNull { userSessions ->
            val sorted = userSessions.sortedBy { it.fromTimeMillis }
            val firstSession = sorted.firstOrNull() ?: return@mapNotNull null
            if (firstSession.fromTimeMillis !in fromMs..toMs) return@mapNotNull null

            val u = userMap[firstSession.username]
            val profName = u?.actualProfile?.ifBlank { "-" } ?: "-"
            val price = profMap[profName]?.price ?: 0.0
            val port = firstSession.nasPortId.ifBlank { "-" }
            val periodSessions = sorted.filter { it.fromTimeMillis in fromMs..toMs }

            CardSaleSummary(
                username = firstSession.username,
                profile = profName,
                price = price,
                firstUseMillis = firstSession.fromTimeMillis,
                firstUseDateStr = outDf.format(Date(firstSession.fromTimeMillis)),
                port = port,
                sessionCount = periodSessions.size,
                totalDownload = periodSessions.sumOf { it.downloadBytes },
                totalUpload = periodSessions.sumOf { it.uploadBytes }
            )
        }.filter { s ->
            (portFilter == "ALL" || s.port == portFilter) && (profileFilter == "ALL" || s.profile == profileFilter)
        }.sortedByDescending { it.firstUseMillis }
    }

    val totalRevenue = summaries.sumOf { it.price }
    val totalTraffic = summaries.sumOf { it.totalDownload + it.totalUpload }
    val availablePorts = remember(sessions) { sessions.map { it.nasPortId }.filter { it.isNotBlank() }.distinct() }

    Box(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ط¥ط¯ط§ط±ط© ظ…ط¨ظٹط¹ط§طھ User Manager", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
            }

            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(fromDate, { fromDate = it }, label = { Text("ظ…ظ† (yyyy-MM-dd)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(toDate, { toDate = it }, label = { Text("ط¥ظ„ظ‰ (yyyy-MM-dd)") }, modifier = Modifier.weight(1f), singleLine = true)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !loading,
                        onClick = { scope.launch { loading = true; sessions = routerRepo.fetchUmSessionsOnDemand(); loaded = true; loading = false } },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                        modifier = Modifier.weight(1f)
                    ) { Text(if (loading) "ط¬ط§ط±ظٹ ط§ظ„طھط­ظ…ظٹظ„..." else "طھط­ظ…ظٹظ„ ط§ظ„ظ…ط¨ظٹط¹ط§طھ", fontWeight = FontWeight.Bold) }

                    Button(
                        enabled = loaded,
                        onClick = {
                            scope.launch {
                                coreRepo.db.salesArchiveDao().upsert(
                                    DailySalesArchiveEntity(
                                        dateKey = fromDate,
                                        uniqueCardsCount = summaries.size,
                                        totalRevenue = totalRevenue,
                                        totalDownloadBytes = summaries.sumOf { it.totalDownload },
                                        totalUploadBytes = summaries.sumOf { it.totalUpload },
                                        portBreakdownJson = summaries.groupBy { it.port }.mapValues { it.value.size }.toString(),
                                        profileBreakdownJson = summaries.groupBy { it.profile }.mapValues { it.value.size }.toString()
                                    )
                                )
                                msg = "طھظ… ط­ظپط¸ ظ…ط¨ظٹط¹ط§طھ $fromDate ظپظٹ ط§ظ„ط£ط±ط´ظٹظپ ط§ظ„ظ…ط­ظ„ظٹ"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy),
                        modifier = Modifier.weight(1f)
                    ) { Text("ط­ظپط¸ ط¨ط§ظ„ط£ط±ط´ظٹظپ", fontWeight = FontWeight.Bold) }
                }

                if (msg != null) Text(msg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)

                if (loaded) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var expP by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { expP = true }, modifier = Modifier.fillMaxWidth()) { Text("ط§ظ„ظ…ظ†ظپط°: $portFilter", color = DiaColors.TextPrimary) }
                            DropdownMenu(expanded = expP, onDismissRequest = { expP = false }) {
                                DropdownMenuItem(text = { Text("ط§ظ„ظƒظ„") }, onClick = { portFilter = "ALL"; expP = false })
                                availablePorts.forEach { p -> DropdownMenuItem(text = { Text(p) }, onClick = { portFilter = p; expP = false }) }
                            }
                        }
                        var expPr by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { expPr = true }, modifier = Modifier.fillMaxWidth()) { Text("ط§ظ„ط¨ط§ظ‚ط©: $profileFilter", color = DiaColors.TextPrimary) }
                            DropdownMenu(expanded = expPr, onDismissRequest = { expPr = false }) {
                                DropdownMenuItem(text = { Text("ط§ظ„ظƒظ„") }, onClick = { profileFilter = "ALL"; expPr = false })
                                vm.umProfiles.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { profileFilter = p.name; expPr = false }) }
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF065F46))) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("ط§ظ„ظ‚ظٹظ…ط© ط§ظ„ظƒظ„ظٹط©: ${totalRevenue.toInt()} ط±ظٹط§ظ„", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Text("ط¹ط¯ط¯ ط§ظ„ظƒط±ظˆطھ: ${summaries.size} â€¢ ط§ظ„طھط­ظ…ظٹظ„+ط§ظ„ط±ظپط¹: ${RouterOsTimeParser.formatBytes(totalTraffic)}", color = Color.White, fontSize = 12.sp)
                        }
                    }

                    Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        LazyColumn(state = listState) {
                            item {
                                Row(Modifier.background(DiaColors.Navy).padding(8.dp)) {
                                    Text("#", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                    Text("ط§ظ„ظƒط±طھ", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                                    Text("ط§ظ„ط¨ط§ظ‚ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(65.dp))
                                    Text("طھط§ط±ظٹط® ط§ظ„ظپطھط­", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
                                    Text("ط§ظ„ظ…ظ†ظپط°", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                                    Text("ط§ظ„ط§ط³طھظ‡ظ„ط§ظƒ", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp))
                                    Text("ط§ظ„ط³ط¹ط±", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(65.dp))
                                }
                            }
                            itemsIndexed(summaries) { idx, s ->
                                Row(Modifier.background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(8.dp)) {
                                    Text("${idx + 1}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary, modifier = Modifier.width(34.dp))
                                    Text(s.username, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.width(110.dp))
                                    Text(s.profile, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(65.dp))
                                    Text(s.firstUseDateStr, fontWeight = FontWeight.SemiBold, color = DiaColors.TextPrimary, modifier = Modifier.width(120.dp))
                                    Text(s.port, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(80.dp))
                                    Text(RouterOsTimeParser.formatBytes(s.totalDownload + s.totalUpload), fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.width(90.dp))
                                    Text("${s.price.toInt()}", fontWeight = FontWeight.ExtraBold, color = DiaColors.Green, modifier = Modifier.width(65.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }, containerColor = DiaColors.Navy) { Text("â–²", color = Color.White) }
            SmallFloatingActionButton(onClick = { scope.launch { if (summaries.isNotEmpty()) listState.animateScrollToItem(summaries.size) } }, containerColor = DiaColors.Navy) { Text("â–¼", color = Color.White) }
        }
    }
}