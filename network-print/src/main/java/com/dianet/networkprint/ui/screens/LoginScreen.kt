package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.CoreRepository
import com.dianet.core.db.RouterLoginHistoryEntity
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.R
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onLoginSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val savedHistory by coreRepo.db.loginHistoryDao().observeAll().collectAsState(initial = emptyList())

    var ip by remember { mutableStateOf("10.75.0.1") }
    var port by remember { mutableStateOf("8728") }
    var user by remember { mutableStateOf("admin") }
    var pass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var loadUm by remember { mutableStateOf(true) }
    var saveLogin by remember { mutableStateOf(true) }
    var showSavedDrawer by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().background(DiaColors.Background).verticalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(DiaColors.Coral, DiaColors.CoralDark)))
                .padding(top = 24.dp, bottom = 42.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(96.dp).clip(CircleShape).background(Color.White).padding(3.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_dianet_logo),
                        contentDescription = "ط´ط¹ط§ط± ط¶ظٹط§ط، ظ†طھ",
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("DiaUMS MOBILE", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("MikroTik RouterOS v6 API", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-24).dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(6.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        label = { Text("IP / DNS", fontSize = 12.sp, color = DiaColors.TextPrimary) },
                        singleLine = true,
                        modifier = Modifier.weight(1.7f)
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        modifier = Modifier.weight(0.75f)
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val found = MndpDiscovery.discover()
                                if (found.isNotEmpty()) ip = found.first().ip
                                else errorMsg = "ظ„ظ… ظٹطھظ… ط§ظ„ط¹ط«ظˆط± ط¹ظ„ظ‰ ط±ط§ظˆطھط± ط¹ط¨ط± ط§ظ„ط§ط³طھظƒط´ط§ظپ ط§ظ„طھظ„ظ‚ط§ط¦ظٹ"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)
                    ) { Text("ط§ط³طھظƒط´ط§ظپ", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }

                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("ط§ط³ظ… ط§ظ„ظ…ط³طھط®ط¯ظ…", color = DiaColors.TextPrimary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("ظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±", color = DiaColors.TextPrimary) },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPass = !showPass }) {
                            Text(if (showPass) "ط¥ط®ظپط§ط،" else "ط¥ط¸ظ‡ط§ط±", fontSize = 11.sp, color = DiaColors.Navy)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("طھط­ظ…ظٹظ„ User Managerطں", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, fontSize = 13.sp)
                    Row {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = loadUm, onClick = { loadUm = true })
                            Text("ظ†ط¹ظ…", color = DiaColors.TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !loadUm, onClick = { loadUm = false })
                            Text("ظ„ط§", color = DiaColors.TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = saveLogin, onCheckedChange = { saveLogin = it })
                    Text("ط­ظپط¸ ط¨ظٹط§ظ†ط§طھ ط§ظ„ط¯ط®ظˆظ„ ظپظٹ ط§ظ„ط³ط¬ظ„", color = DiaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = DiaColors.Red, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    enabled = !loading,
                    onClick = {
                        scope.launch {
                            loading = true; errorMsg = null
                            try {
                                val p = port.toIntOrNull() ?: 8728
                                sessionService.startForegroundOperation("ظ…طھطµظ„ ط¨ظ€ $ip:$p")
                                sessionService.client.connectAndLogin(ip.trim(), p, user.trim(), pass)
                                if (!routerRepo.verifyApiServiceEnabled()) throw MikroTikApiException("ط®ط¯ظ…ط© API ظ…ط؛ظ„ظ‚ط© ط¹ظ„ظ‰ ط§ظ„ط±ط§ظˆطھط±")
                                vm.routerInfo = routerRepo.fetchRouterInfo()
                                vm.currentCustomer = routerRepo.fetchDefaultCustomer()
                                if (loadUm) {
                                    vm.umProfiles = routerRepo.fetchUmProfiles()
                                    vm.umUsers = routerRepo.fetchUmUsers()
                                }
                                if (saveLogin) {
                                    coreRepo.db.loginHistoryDao().upsert(
                                        RouterLoginHistoryEntity(
                                            label = vm.routerInfo?.identity ?: ip,
                                            host = ip.trim(),
                                            apiPort = p,
                                            username = user.trim(),
                                            password = pass,
                                            loadUserManagerDefault = loadUm
                                        )
                                    )
                                }
                                onLoginSuccess()
                            } catch (e: Exception) {
                                errorMsg = "ظپط´ظ„ ط§ظ„ط¯ط®ظˆظ„: ${e.message}"
                            } finally {
                                loading = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                    else Text("طھط³ط¬ظٹظ„ ط§ظ„ط¯ط®ظˆظ„", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFF1F5F9)).clickable { showSavedDrawer = !showSavedDrawer }.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ط³ط¬ظ„ ط§ظ„ط¯ط®ظˆظ„ ط§ظ„ظ…ط­ظپظˆط¸ (${savedHistory.size})", fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                    Text(if (showSavedDrawer) "â–²" else "â–¼", color = DiaColors.Navy)
                }
                if (showSavedDrawer) {
                    savedHistory.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                ip = item.host; port = item.apiPort.toString(); user = item.username; pass = item.password; loadUm = item.loadUserManagerDefault
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(item.label, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                                Text("${item.host}:${item.apiPort} (${item.username})", fontSize = 12.sp, color = DiaColors.TextSecondary)
                            }
                            Text("طھط¹ط¨ط¦ط©", color = DiaColors.Green, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "طھظ… ط§ظ„طھط·ظˆظٹط±: ظ…. ط­ظ…ظˆط¯ ظپط§ط±ط³",
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
            color = DiaColors.Navy,
            fontSize = 13.sp
        )
    }
}