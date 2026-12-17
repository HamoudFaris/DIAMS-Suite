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
import com.dianet.core.db.CoreRepository
import com.dianet.core.db.PointOfSaleEntity
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun PosScreen(coreRepo: CoreRepository, vm: SharedSessionViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list by coreRepo.db.posDao().observeAll().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ظ†ظ‚ط§ط· ط§ظ„ط¨ظٹط¹", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("ط§ط³ظ… ظ†ظ‚ط·ط© ط§ظ„ط¨ظٹط¹") }, modifier = Modifier.weight(1f))
                Button(onClick = {
                    if (name.isNotBlank()) scope.launch { coreRepo.db.posDao().insert(PointOfSaleEntity(name = name.trim())); name = "" }
                }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral)) { Text("ط¥ط¶ط§ظپط©") }
            }
            LazyColumn {
                itemsIndexed(list) { idx, p ->
                    val tag = "POS:${p.name}"
                    val used = vm.umUsers.count { it.comment.contains(tag) && it.isUsedOrActive }
                    val unused = vm.umUsers.count { it.comment.contains(tag) && it.isUnused }
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${idx + 1}. ${p.name}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                            Text("ظ…ط³طھط®ط¯ظ…: $used | ط¬ط¯ظٹط¯: $unused | ط§ظ„ظ…ط¬ظ…ظˆط¹: ${used + unused}", fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SlideActiveScreen(routerRepo: RouterOsV6Repository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<UmSessionModel>>(emptyList()) }
    var fetched by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط§ظ„ظ…ط³طھط®ط¯ظ…ظٹظ† ط§ظ„ظ†ط´ط·ظٹظ†", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scope.launch { list = routerRepo.fetchUmSessionsOnDemand().filter { it.active }; fetched = true } }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral), modifier = Modifier.fillMaxWidth()) {
                Text(if (fetched) "طھط­ط¯ظٹط« ط§ظ„ظ†ط´ط·ظٹظ† (${list.size})" else "ط¬ظ„ط¨ ط§ظ„ظ…ط³طھط®ط¯ظ…ظٹظ† ط§ظ„ظ†ط´ط·ظٹظ† ط§ظ„ط¢ظ†", fontWeight = FontWeight.Bold)
            }
            LazyColumn {
                itemsIndexed(list) { idx, s ->
                    Row(Modifier.fillMaxWidth().background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${idx + 1}. ${s.username} (${s.nasPortId})", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                        Text(s.userIp, fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                    }
                }
            }
        }
    }
}

@Composable
fun SlideDevicesScreen(routerRepo: RouterOsV6Repository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<NeighborDeviceModel>>(emptyList()) }
    var fetched by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط£ط¬ظ‡ط²ط© ط§ظ„ط¨ط« (Neighbors + Host)", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scope.launch { list = routerRepo.fetchBroadcastDevicesOnDemand(); fetched = true } }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral), modifier = Modifier.fillMaxWidth()) {
                Text(if (fetched) "طھط­ط¯ظٹط« ط£ط¬ظ‡ط²ط© ط§ظ„ط¨ط« (${list.size})" else "ط¬ظ„ط¨ ط£ط¬ظ‡ط²ط© ط§ظ„ط¨ط« ط§ظ„ط¢ظ†", fontWeight = FontWeight.Bold)
            }
            LazyColumn {
                itemsIndexed(list) { idx, d ->
                    Row(Modifier.fillMaxWidth().background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("${idx + 1}. ${d.identity}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                            Text("${d.interfaceName} â€¢ ${d.macAddress}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary)
                        }
                        Text(d.address, fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                    }
                }
            }
        }
    }
}

@Composable
fun SlideBindingScreen(routerRepo: RouterOsV6Repository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<IpBindingModel>>(emptyList()) }
    var fetched by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ظ‚ط§ط¦ظ…ط© ط§ظ„ط­ط¸ط± (IP Binding)", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scope.launch { list = routerRepo.fetchIpBindingsOnDemand(); fetched = true } }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral), modifier = Modifier.fillMaxWidth()) {
                Text(if (fetched) "طھط­ط¯ظٹط« ط§ظ„ظ‚ط§ط¦ظ…ط© (${list.size})" else "ط¬ظ„ط¨ ظ‚ط§ط¦ظ…ط© ط§ظ„ط­ط¸ط± ط§ظ„ط¢ظ†", fontWeight = FontWeight.Bold)
            }
            LazyColumn {
                itemsIndexed(list) { idx, b ->
                    Row(Modifier.fillMaxWidth().background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("${idx + 1}. ${b.comment.ifBlank { b.macAddress }}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                            Text("${b.macAddress} â€¢ ${b.address}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary)
                        }
                        Text(b.type, fontWeight = FontWeight.ExtraBold, color = if (b.type == "blocked") DiaColors.Red else DiaColors.Green)
                    }
                }
            }
        }
    }
}

@Composable
fun SlideInfoScreen(routerRepo: RouterOsV6Repository, vm: SharedSessionViewModel, onBack: () -> Unit) {
    val info = vm.routerInfo
    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ظ…ط¹ظ„ظˆظ…ط§طھ ط§ظ„ط±ط§ظˆطھط±", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Card(Modifier.padding(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ط§ظ„ط§ط³ظ…: ${info?.identity ?: "-"}", fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary)
                Text("ط§ظ„ظ†ط¸ط§ظ…: RouterOS ${info?.version ?: "6.x"}", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                Text("ط§ظ„ظ…ظˆط¯ظٹظ„: ${info?.boardName ?: "-"}", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                Text("ط§ظ„ظ…ط¹ط§ظ„ط¬: ${info?.cpuLoad ?: 0}%", fontWeight = FontWeight.Bold, color = DiaColors.CoralDark)
                Text("ط§ظ„ط°ط§ظƒط±ط© ط§ظ„ظ…طھط§ط­ط©: ${RouterOsTimeParser.formatBytes(info?.freeMemoryBytes ?: 0L)}", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                Text("ظ…ط¯ط© ط§ظ„طھط´ط؛ظٹظ„: ${info?.uptime ?: "-"}", fontWeight = FontWeight.Bold, color = DiaColors.Navy)
            }
        }
    }
}