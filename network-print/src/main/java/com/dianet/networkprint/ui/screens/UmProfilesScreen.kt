package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.ui.navigation.SharedSessionViewModel
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.launch

@Composable
fun UmProfilesScreen(
    routerRepo: RouterOsV6Repository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var editingProfile by remember { mutableStateOf<UmProfileModel?>(null) }
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var dataLimit by remember { mutableStateOf("") }
    var uptimeLimit by remember { mutableStateOf("") }
    var validity by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    fun clearFields() {
        editingProfile = null; name = ""; price = ""; dataLimit = ""; uptimeLimit = ""; validity = ""
    }

    Column(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Row(Modifier.fillMaxWidth().background(DiaColors.Coral).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ط¨ط§ظ‚ط§طھ ط§ظ„ط¨ط±ظˆظپط§ظٹظ„ط§طھ (User Manager)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
        }

        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (editingProfile == null) "ط¥ط¶ط§ظپط© ط¨ط§ظ‚ط© ط¬ط¯ظٹط¯ط©" else "ظ‚ظٹط¯ ط§ظ„طھط¹ط¯ظٹظ„: ${editingProfile!!.name}",
                            fontWeight = FontWeight.ExtraBold,
                            color = if (editingProfile == null) DiaColors.Navy else DiaColors.AmberBorder
                        )
                        if (editingProfile != null) TextButton(onClick = { clearFields() }) { Text("ط¥ظ„ط؛ط§ط، ط§ظ„طھط¹ط¯ظٹظ„") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(name, { name = it }, label = { Text("ط§ط³ظ… ط§ظ„ط¨ط§ظ‚ط©") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(price, { price = it.filter(Char::isDigit) }, label = { Text("ط§ظ„ط³ط¹ط±") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(dataLimit, { dataLimit = it }, label = { Text("ط§ظ„طھط­ظ…ظٹظ„ (2G)") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(uptimeLimit, { uptimeLimit = it }, label = { Text("ط§ظ„ظˆظ‚طھ (12h)") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(validity, { validity = it }, label = { Text("ط§ظ„طµظ„ط§ط­ظٹط© (4d)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            scope.launch {
                                routerRepo.saveOrUpdateUmProfile(
                                    existingProfile = editingProfile,
                                    customer = vm.currentCustomer,
                                    name = name.trim(),
                                    price = price.toDoubleOrNull() ?: 0.0,
                                    validity = validity.ifBlank { "1d" },
                                    transferLimitBytes = RouterOsTimeParser.parseBytes(dataLimit),
                                    uptimeLimit = uptimeLimit.ifBlank { "0s" }
                                )
                                vm.umProfiles = routerRepo.fetchUmProfiles()
                                msg = if (editingProfile == null) "طھظ… ط¥ط¶ط§ظپط© ط§ظ„ط¨ط§ظ‚ط©" else "طھظ… طھط¹ط¯ظٹظ„ ط§ظ„ط¨ط§ظ‚ط© ط¨ظ†ط¬ط§ط­"
                                clearFields()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (editingProfile == null) "ط¥ط¶ط§ظپط© ط§ظ„ط¨ط§ظ‚ط©" else "ط­ظپط¸ ط§ظ„طھط¹ط¯ظٹظ„ط§طھ ظپظٹ User Manager", fontWeight = FontWeight.Bold) }
                    if (msg != null) Text(msg!!, color = DiaColors.Green, fontWeight = FontWeight.Bold)
                }
            }

            Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                LazyColumn {
                    item {
                        Row(Modifier.background(DiaColors.Navy).padding(8.dp)) {
                            Text("ط§ط³ظ… ط§ظ„ط¨ط§ظ‚ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(100.dp))
                            Text("ط§ظ„ط³ط¹ط±", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                            Text("ط§ظ„طھط­ظ…ظٹظ„", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(85.dp))
                            Text("ط§ظ„ظˆظ‚طھ", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                            Text("ط§ظ„طµظ„ط§ط­ظٹط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                        }
                    }
                    itemsIndexed(vm.umProfiles) { idx, p ->
                        val isEditing = editingProfile?.id == p.id
                        Row(
                            Modifier
                                .then(if (isEditing) Modifier.shadow(4.dp).border(2.dp, DiaColors.AmberBorder) else Modifier)
                                .background(if (isEditing) DiaColors.AmberBg else if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC))
                                .clickable {
                                    editingProfile = p; name = p.name; price = p.price.toInt().toString()
                                    dataLimit = RouterOsTimeParser.formatBytes(p.transferLimitBytes)
                                    uptimeLimit = p.uptimeLimit; validity = p.validity
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text(p.name, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.width(100.dp))
                            Text("${p.price.toInt()}", fontWeight = FontWeight.Bold, color = DiaColors.Green, modifier = Modifier.width(70.dp))
                            Text(RouterOsTimeParser.formatBytes(p.transferLimitBytes), fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.width(85.dp))
                            Text(p.uptimeLimit, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.width(80.dp))
                            Text(p.validity, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(80.dp))
                        }
                    }
                }
            }
        }
    }
}