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
import com.dianet.core.db.*
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun HotspotScreen(routerRepo: RouterOsV6Repository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf("default") }
    var limitUptime by remember { mutableStateOf("1d 00:00:00") }
    var limitData by remember { mutableStateOf("2G") }
    var comment by remember { mutableStateOf("price=200") }
    var users by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var msg by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ظ‡ظˆطھط³ط¨ظˆطھ (Hotspot RouterOS v6)", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(username, { username = it }, label = { Text("ط§ط³ظ… ط§ظ„ظ…ط³طھط®ط¯ظ…") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(password, { password = it }, label = { Text("ظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±") }, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(profile, { profile = it }, label = { Text("ط§ظ„ط¨ط±ظˆظپط§ظٹظ„") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(limitUptime, { limitUptime = it }, label = { Text("ط§ظ„ظˆظ‚طھ") }, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(limitData, { limitData = it }, label = { Text("ط§ظ„طھط­ظ…ظٹظ„") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(comment, { comment = it }, label = { Text("ط§ظ„طھط¹ظ„ظٹظ‚/ط§ظ„ط³ط¹ط±") }, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                routerRepo.addHotspotUser(username, password, profile, limitUptime, RouterOsTimeParser.parseBytes(limitData), comment)
                                msg = "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط© ط¥ظ„ظ‰ /ip/hotspot/user"
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral), modifier = Modifier.weight(1f)) { Text("ط¥ط¶ط§ظپط© ظƒط±طھ") }
                        Button(onClick = { scope.launch { users = routerRepo.fetchHotspotUsers() } }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy), modifier = Modifier.weight(1f)) { Text("ط¬ظ„ط¨ ط§ظ„ظƒط±ظˆطھ") }
                    }
                    if (msg != null) Text(msg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(users) { idx, u ->
                    Row(Modifier.fillMaxWidth().background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(8.dp)) {
                        Text("${idx + 1}. ${u["name"] ?: "-"} | ${u["profile"] ?: "-"} | ${u["comment"] ?: ""}", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun BroadbandScreen(
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val savedConfig by coreRepo.db.broadbandAutomationDao().observeConfig().collectAsState(initial = null)

    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf(vm.umProfiles.firstOrNull()?.name ?: "PPPoE-4M") }
    var subscriberLabel by remember { mutableStateOf("") }

    var autoRenewEnabled by remember(savedConfig) { mutableStateOf(savedConfig?.autoRenewEnabled ?: false) }
    var botToken by remember(savedConfig) { mutableStateOf(savedConfig?.telegramBotToken ?: "") }
    var chatId by remember(savedConfig) { mutableStateOf(savedConfig?.telegramChatId ?: "") }
    var webhookUrl by remember(savedConfig) { mutableStateOf(savedConfig?.paymentWebhookUrl ?: "") }
    var smsRegex by remember(savedConfig) { mutableStateOf(savedConfig?.smsNotificationRegex ?: "") }
    var msg by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط¨ط±ظˆط¯ط¨ط§ظ†ط¯ (PPPoE â€¢ RADIUS)", color = Color.White, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ط¥ط¶ط§ظپط© / طھط¬ط¯ظٹط¯ ظ…ط´طھط±ظƒ ط¨ط±ظˆط¯ط¨ط§ظ†ط¯ ظٹط¯ظˆظٹط§ظ‹", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy)
                    OutlinedTextField(subscriberLabel, { subscriberLabel = it }, label = { Text("ط§ط³ظ… ط§ظ„ظ…ط´طھط±ظƒ") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(account, { account = it }, label = { Text("ط­ط³ط§ط¨ ط§ظ„ظ…ظˆط¯ظ…") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(password, { password = it }, label = { Text("ظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(profile, { profile = it }, label = { Text("ط§ظ„ط¨ط§ظ‚ط© ظپظٹ User Manager") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        scope.launch {
                            routerRepo.addBroadbandSubscriberViaUm(vm.currentCustomer, account.trim(), password, profile.trim(), subscriberLabel.trim())
                            msg = "طھظ…طھ ط¥ط¶ط§ظپط© ظˆطھظپط¹ظٹظ„ ط§ظ„ظ…ط´طھط±ظƒ ط¨ظ†ط¬ط§ط­"
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral), modifier = Modifier.fillMaxWidth()) {
                        Text("ط¥ط¶ط§ظپط© ظˆطھظپط¹ظٹظ„ ط§ظ„ظ…ط´طھط±ظƒ", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط±ط¨ط· ط§ظ„طھظ„ظ‚ط§ط¦ظٹ ط§ظ„ظ…ط³طھظ‚ط¨ظ„ظٹط© (ط¨ظˆطھ طھظ„ظٹط¬ط±ط§ظ… ظˆط¥ط´ط¹ط§ط±ط§طھ ط§ظ„ط¯ظپط¹)", fontWeight = FontWeight.ExtraBold, color = Color(0xFF92400E))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("طھظپط¹ظٹظ„ ط§ظ„ط£طھظ…طھط© ط¹ظ†ط¯ ط¬ط§ظ‡ط²ظٹط© ط§ظ„ط¨ظˆطھ", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                        Switch(checked = autoRenewEnabled, onCheckedChange = { autoRenewEnabled = it })
                    }
                    OutlinedTextField(botToken, { botToken = it }, label = { Text("Telegram Bot Token") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(chatId, { chatId = it }, label = { Text("Telegram Chat ID") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(webhookUrl, { webhookUrl = it }, label = { Text("ط±ط§ط¨ط· Webhook / ط§ظ„ط®ط§ط¯ظ…") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(smsRegex, { smsRegex = it }, label = { Text("ظ†ظ…ط· ط§ط³طھط®ط±ط§ط¬ ط§ظ„ط¯ظپط¹ (Regex)") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        scope.launch {
                            coreRepo.db.broadbandAutomationDao().save(
                                BroadbandAutomationConfigEntity(
                                    autoRenewEnabled = autoRenewEnabled,
                                    telegramBotToken = botToken.trim(),
                                    telegramChatId = chatId.trim(),
                                    paymentWebhookUrl = webhookUrl.trim(),
                                    smsNotificationRegex = smsRegex.trim()
                                )
                            )
                            msg = "طھظ… ط­ظپط¸ ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط£طھظ…طھط© ط§ظ„ظ…ط³طھظ‚ط¨ظ„ظٹط© ظپظٹ Core Database"
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy), modifier = Modifier.fillMaxWidth()) {
                        Text("ط­ظپط¸ ط¥ط¹ط¯ط§ط¯ط§طھ ط§ظ„ط±ط¨ط· ط§ظ„طھظ„ظ‚ط§ط¦ظٹ", fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (msg != null) Text(msg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)
        }
    }
}