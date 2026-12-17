package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.mikrotik.RouterOsV6Repository
import com.dianet.networkprint.ui.navigation.Routes
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    routerRepo: RouterOsV6Repository,
    vm: SharedSessionViewModel,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var liveTab by remember { mutableStateOf("ط§ظ„ظƒظ„") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val usedCount = vm.umUsers.count { it.isUsedOrActive && it.actualProfile.isNotBlank() }
    val unusedCount = vm.umUsers.count { it.isUnused && it.actualProfile.isNotBlank() }
    val expiredCount = vm.umUsers.count { it.actualProfile.isBlank() }

    Box(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(DiaColors.Coral, DiaColors.CoralDark))).padding(top = 10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DiaUMS MOBILE", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    TextButton(onClick = onLogout) { Text("ط®ط±ظˆط¬", color = Color.White, fontWeight = FontWeight.Bold) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SlideNavPill("ط§ظ„ظ‚ط§ط¦ظ…ط©", selected = true) {}
                    SlideNavPill("ط§ظ„ظ…ط³طھط®ط¯ظ…ظٹظ† ط§ظ„ظ†ط´ط·ظٹظ†", false) { onNavigate(Routes.SLIDE_ACTIVE) }
                    SlideNavPill("ط£ط¬ظ‡ط²ط© ط§ظ„ط¨ط«", false) { onNavigate(Routes.SLIDE_DEVICES) }
                    SlideNavPill("ظ‚ط§ط¦ظ…ط© ط§ظ„ط­ط¸ط±", false) { onNavigate(Routes.SLIDE_BINDING) }
                    SlideNavPill("ظ…ط¹ظ„ظˆظ…ط§طھ ط§ظ„ط±ط§ظˆطھط±", false) { onNavigate(Routes.SLIDE_INFO) }
                }
            }

            Column(
                Modifier.weight(1f).verticalScroll(scrollState).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (statusMsg != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7))) {
                        Text(statusMsg!!, modifier = Modifier.padding(10.dp), color = DiaColors.Green, fontWeight = FontWeight.Bold)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("CPU: ${vm.routerInfo?.cpuLoad ?: 0}%", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = DiaColors.CoralDark)
                            Text("ط§ظ„طھط´ط؛ظٹظ„: ${vm.routerInfo?.uptime ?: "-"}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = DiaColors.TextPrimary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ط§ظ„ظƒظ„", "ظٹظˆط²ط± ظ…ط§ظ†ط¬ط±", "ظ‡ظˆطھط³ط¨ظˆطھ", "ط¨ط±ظˆط¯ط¨ط§ظ†ط¯").forEach { tab ->
                                FilterChip(
                                    selected = liveTab == tab,
                                    onClick = { liveTab = tab },
                                    label = { Text(tab, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatBox("ظ…ط³طھط®ط¯ظ…ط©", usedCount.toString(), DiaColors.Navy, Modifier.weight(1f))
                            StatBox("ط؛ظٹط± ظ…ط³طھط®ط¯ظ…ط©", unusedCount.toString(), DiaColors.Green, Modifier.weight(1f))
                            StatBox("ظ…ظ†طھظ‡ظٹط©", expiredCount.toString(), DiaColors.Red, Modifier.weight(1f))
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickActionCard("ظ†ظ‚ط§ط· ط§ظ„ط¨ظٹط¹", Modifier.weight(1f)) { onNavigate(Routes.POS) }
                    QuickActionCard("ط¥ط¹ط§ط¯ط© ط§ظ„طھط´ط؛ظٹظ„", Modifier.weight(1f)) {
                        scope.launch { routerRepo.rebootRouter(); statusMsg = "طھظ… ط¥ط±ط³ط§ظ„ ط£ظ…ط± ط¥ط¹ط§ط¯ط© ط§ظ„طھط´ط؛ظٹظ„" }
                    }
                    QuickActionCard("ظ†ط³ط®ط© ط§ط­طھظٹط§ط·ظٹط©", Modifier.weight(1f)) {
                        scope.launch { routerRepo.backupRouterConfig("dianet_cfg"); statusMsg = "طھظ… ط­ظپط¸ ط§ظ„ظ†ط³ط®ط© ط§ظ„ط§ط­طھظٹط§ط·ظٹط© ط¹ظ„ظ‰ ط§ظ„ط±ط§ظˆطھط±" }
                    }
                }

                SectionBox("ظٹظˆط²ط± ظ…ط§ظ†ط¬ط± (User Manager)") {
                    TwoPerRowGrid(
                        listOf(
                            "ط¥ط¶ط§ظپط© ظ…ط³طھط®ط¯ظ…ظٹظ†" to { onNavigate(Routes.UM_ADD) },
                            "ط­ط°ظپ ظƒط±ظˆطھ ظ…ظ†طھظ‡ظٹط©" to { onNavigate(Routes.UM_EXPIRED) },
                            "ط¥ط¯ط§ط±ط© ط§ظ„ظ…ط¨ظٹط¹ط§طھ" to { onNavigate(Routes.UM_SALES) },
                            "ط¥ط¯ط§ط±ط© ط§ظ„ظƒط±ظˆطھ" to { onNavigate(Routes.UM_MANAGE) },
                            "ط¨ط§ظ‚ط§طھ ط§ظ„ط¨ط±ظˆظپط§ظٹظ„ط§طھ" to { onNavigate(Routes.UM_PROFILES) },
                            "ط¥ط¹ط§ط¯ط© ط§ظ„ط¨ظ†ط§ط، (Rebuild)" to {
                                scope.launch { routerRepo.rebuildUmDatabase(); statusMsg = "طھظ…طھ ط¥ط¹ط§ط¯ط© ط¨ظ†ط§ط، ظ‚ط§ط¹ط¯ط© User Manager ط¨ظ†ط¬ط§ط­" }
                            },
                            "ط¥ط¹ط§ط¯ط© طھط­ظ…ظٹظ„ ط§ظ„ظƒط±ظˆطھ" to {
                                scope.launch {
                                    vm.umProfiles = routerRepo.fetchUmProfiles()
                                    vm.umUsers = routerRepo.fetchUmUsers()
                                    statusMsg = "طھظ… طھط­ط¯ظٹط« ${vm.umUsers.size} ظƒط±طھ ظ…ظ† ط§ظ„ط³ظٹط±ظپط±"
                                }
                            },
                            "ظ†ط³ط®ط© ط§ط­طھظٹط§ط·ظٹط© UM" to {
                                scope.launch { routerRepo.backupUmDatabase("um_backup"); statusMsg = "طھظ… ط­ظپط¸ ظ†ط³ط®ط© User Manager" }
                            },
                            "ط§ظ„ط£ط±ط´ظٹظپ ط§ظ„ظ…ط­ظ„ظٹ ظˆط§ظ„ظ…ط¨ظٹط¹ط§طھ" to { onNavigate(Routes.LOCAL_ARCHIVE) },
                            "ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط·ط¨ط§ط¹ط© ظˆط§ظ„ظ€ PDF" to { onNavigate(Routes.PRINT_DESIGNER) }
                        )
                    )
                }

                SectionBox("ظ‡ظˆطھط³ط¨ظˆطھ (Hotspot)") {
                    TwoPerRowGrid(
                        listOf(
                            "ط¥ط¯ط§ط±ط© ظˆط£ط¯ظˆط§طھ ظ‡ظˆطھط³ط¨ظˆطھ" to { onNavigate(Routes.HOTSPOT_MENU) },
                            "ط¥ط¶ط§ظپط© ظ…ط³طھط®ط¯ظ…ظٹظ† ظ‡ظˆطھط³ط¨ظˆطھ" to { onNavigate(Routes.HOTSPOT_MENU) }
                        )
                    )
                }

                SectionBox("ط¨ط±ظˆط¯ط¨ط§ظ†ط¯ (Broadband PPPoE)") {
                    TwoPerRowGrid(
                        listOf(
                            "ط¥ط¯ط§ط±ط© ظˆطھط¬ط¯ظٹط¯ ط§ظ„ظ…ط´طھط±ظƒظٹظ†" to { onNavigate(Routes.BROADBAND_MENU) },
                            "ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط£طھظ…طھط© (طھظ„ظٹط¬ط±ط§ظ…)" to { onNavigate(Routes.BROADBAND_MENU) }
                        )
                    )
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(onClick = { scope.launch { scrollState.animateScrollTo(0) } }, containerColor = DiaColors.Navy) {
                Text("â–²", color = Color.White, fontWeight = FontWeight.Bold)
            }
            SmallFloatingActionButton(onClick = { scope.launch { scrollState.animateScrollTo(scrollState.maxValue) } }, containerColor = DiaColors.Navy) {
                Text("â–¼", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SlideNavPill(title: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(title, color = if (selected) Color.White else Color.White.copy(alpha = 0.85f), fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold, fontSize = 12.sp)
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier.background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = color)
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
    }
}

@Composable
private fun QuickActionCard(title: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(title, fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SectionBox(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
        Column {
            Box(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
            Box(Modifier.padding(10.dp)) { content() }
        }
    }
}

@Composable
private fun TwoPerRowGrid(items: List<Pair<String, () -> Unit>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, action) ->
                    Surface(
                        modifier = Modifier.weight(1f).clickable(onClick = action),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Box(Modifier.padding(12.dp), contentAlignment = Alignment.CenterStart) {
                            Text(label, fontWeight = FontWeight.Bold, color = DiaColors.Navy, fontSize = 12.sp)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}