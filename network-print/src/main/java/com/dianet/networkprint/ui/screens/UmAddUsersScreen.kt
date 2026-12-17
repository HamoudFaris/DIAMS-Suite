package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import java.security.SecureRandom

data class GeneratedCardRow(
    val username: String,
    val password: String,
    val profile: String,
    val posName: String?,
    val status: String
)

@Composable
fun UmAddUsersScreen(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository,
    vm: SharedSessionViewModel,
    onBack: () -> Unit,
    onGoPrint: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val savedTemplates by coreRepo.db.printTemplateDao().observeAll().collectAsState(initial = emptyList())
    val posList by coreRepo.db.posDao().observeAll().collectAsState(initial = emptyList())

    var addScope by remember { mutableStateOf("ط¹ط¯ط©") }
    var uCharset by remember { mutableStateOf("ط£ط±ظ‚ط§ظ… ظپظ‚ط·") }
    var credMode by remember { mutableStateOf("ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظˆظƒظ„ظ…ط© ظ…ط±ظˆط±") }
    var pCharset by remember { mutableStateOf("ط£ط±ظ‚ط§ظ…") }

    var selectedProfile by remember { mutableStateOf(vm.preselectedAddProfile ?: vm.umProfiles.firstOrNull()?.name ?: "200") }
    var selectedPos by remember { mutableStateOf<String?>(null) }
    var countText by remember { mutableStateOf("15") }
    var prefixText by remember { mutableStateOf("") }
    var uLenText by remember { mutableStateOf("8") }
    var pLenText by remember { mutableStateOf("8") }
    var matchUserPass by remember { mutableStateOf(true) }
    var bindOnFirstUse by remember { mutableStateOf(false) }
    var sharedUsers by remember { mutableStateOf(1) }

    var rows by remember { mutableStateOf<List<GeneratedCardRow>>(emptyList()) }
    var adding by remember { mutableStateOf(false) }
    var cancelRequested by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }

    fun generateSafeUniqueCards() {
        val count = if (addScope == "ظˆط§ط­ط¯ ظپظ‚ط·") 1 else (countText.toIntOrNull() ?: 10).coerceIn(1, 500)
        val uLen = (uLenText.toIntOrNull() ?: 8).coerceIn(3, 20)
        val pLen = (pLenText.toIntOrNull() ?: 8).coerceIn(3, 20)
        val existingUsers = vm.umUsers.map { it.username.lowercase() }.toHashSet()
        val rand = SecureRandom()

        fun randomToken(len: Int, mode: String): String {
            val pool = when (mode) {
                "ط£ط±ظ‚ط§ظ… ظپظ‚ط·", "ط£ط±ظ‚ط§ظ…" -> "0123456789"
                "ط­ط±ظˆظپ ظپظ‚ط·" -> "ABCDEFGHJKLMNPQRSTUVWXYZ"
                else -> "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
            }
            return buildString { repeat(len) { append(pool[rand.nextInt(pool.length)]) } }
        }

        val generated = mutableListOf<GeneratedCardRow>()
        val batchSet = HashSet<String>()
        var attempts = 0
        while (generated.size < count && attempts < count * 50) {
            attempts++
            val bodyLen = (uLen - prefixText.trim().length).coerceAtLeast(3)
            val u = prefixText.trim() + randomToken(bodyLen, uCharset)
            if (existingUsers.contains(u.lowercase()) || batchSet.contains(u.lowercase())) continue
            batchSet.add(u.lowercase())
            val p = when {
                credMode == "ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظپظ‚ط·" -> u
                matchUserPass -> u
                else -> randomToken(pLen, pCharset)
            }
            val status = if (matchUserPass && u != p) "ط§ط®طھظ„ط§ظپ ظ…ط·ط§ط¨ظ‚ط©" else "ظ„ظ… ظٹظڈط¶ظپ"
            generated.add(GeneratedCardRow(u, p, selectedProfile, selectedPos, status))
        }
        rows = generated
    }

    Box(Modifier.fillMaxSize().background(DiaColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(DiaColors.Coral).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ط¥ط¶ط§ظپط© ظ…ط³طھط®ط¯ظ…ظٹظ† (User Manager)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                TextButton(onClick = onBack) { Text("â†گ ط±ط¬ظˆط¹", color = Color.White, fontWeight = FontWeight.Bold) }
            }

            LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("ظ†ظˆط¹ ط§ظ„ط¥ط¶ط§ظپط©", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ظˆط§ط­ط¯ ظپظ‚ط·", "ط¹ط¯ط©", "ظ…ط¬ظ…ظˆط¹ط©").forEach { m ->
                                    FilterChip(selected = addScope == m, onClick = {
                                        addScope = m; if (m == "ظˆط§ط­ط¯ ظپظ‚ط·") countText = "1"
                                    }, label = { Text(m, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                }
                            }

                            Text("ط§ط³ظ… ط§ظ„ظ…ط³طھط®ط¯ظ…", fontWeight = FontWeight.ExtraBold, color = DiaColors.Navy, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ط£ط±ظ‚ط§ظ… ظپظ‚ط·", "ط­ط±ظˆظپ ظپظ‚ط·", "ط­ط±ظˆظپ ظˆط£ط±ظ‚ط§ظ…").forEach { m ->
                                    FilterChip(selected = uCharset == m, onClick = { uCharset = m },
                                        label = { Text(m, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظپظ‚ط·", "ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظˆظƒظ„ظ…ط© ظ…ط±ظˆط±").forEach { m ->
                                    FilterChip(selected = credMode == m, onClick = { credMode = m },
                                        label = { Text(m, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                                }
                            }

                            if (credMode == "ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظˆظƒظ„ظ…ط© ظ…ط±ظˆط±") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("ظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                                    listOf("ط£ط±ظ‚ط§ظ…", "ط­ط±ظˆظپ ظˆط£ط±ظ‚ط§ظ…").forEach { m ->
                                        FilterChip(selected = pCharset == m, onClick = { pCharset = m }, label = { Text(m, fontSize = 11.sp) })
                                    }
                                }
                            }

                            if (savedTemplates.isNotEmpty()) {
                                var expTpl by remember { mutableStateOf(false) }
                                OutlinedButton(onClick = { expTpl = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("â­گ ط§ط®طھظٹط§ط± ط¨ط§ظ‚ط© / ظ‚ط§ظ„ط¨ ط·ط¨ط§ط¹ط© ظ…ط­ظپظˆط¸ (${savedTemplates.size})", fontWeight = FontWeight.Bold, color = DiaColors.Navy)
                                }
                                DropdownMenu(expanded = expTpl, onDismissRequest = { expTpl = false }) {
                                    savedTemplates.forEach { t ->
                                        DropdownMenuItem(
                                            text = { Text("${t.templateName} (ط¨ط§ظ‚ط© ${t.linkedProfileName} â€¢ ط·ظˆظ„ ${t.usernameLength})") },
                                            onClick = {
                                                selectedProfile = t.linkedProfileName
                                                uLenText = t.usernameLength.toString()
                                                pLenText = t.passwordLength.toString()
                                                matchUserPass = t.matchUserAndPass
                                                countText = t.defaultCardCount.toString()
                                                expTpl = false
                                            }
                                        )
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                var expProf by remember { mutableStateOf(false) }
                                Box(Modifier.weight(1f)) {
                                    OutlinedButton(onClick = { expProf = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text("ط§ظ„ط¨ط§ظ‚ط©: $selectedProfile", color = DiaColors.TextPrimary, fontWeight = FontWeight.Bold)
                                    }
                                    DropdownMenu(expanded = expProf, onDismissRequest = { expProf = false }) {
                                        vm.umProfiles.forEach { p ->
                                            DropdownMenuItem(text = { Text("${p.name} (${p.price.toInt()})") }, onClick = { selectedProfile = p.name; expProf = false })
                                        }
                                    }
                                }
                                var expPos by remember { mutableStateOf(false) }
                                Box(Modifier.weight(1f)) {
                                    OutlinedButton(onClick = { expPos = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text(selectedPos ?: "ط¨ط¯ظˆظ† ظ†ظ‚ط·ط© ط¨ظٹط¹", color = DiaColors.TextPrimary, fontWeight = FontWeight.Bold)
                                    }
                                    DropdownMenu(expanded = expPos, onDismissRequest = { expPos = false }) {
                                        DropdownMenuItem(text = { Text("ط¨ط¯ظˆظ† ظ†ظ‚ط·ط© ط¨ظٹط¹") }, onClick = { selectedPos = null; expPos = false })
                                        posList.forEach { pos ->
                                            DropdownMenuItem(text = { Text(pos.name) }, onClick = { selectedPos = pos.name; expPos = false })
                                        }
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(countText, { countText = it.filter(Char::isDigit) }, label = { Text("ط¹ط¯ط¯ ط§ظ„ظƒط±ظˆطھ") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(prefixText, { prefixText = it }, label = { Text("ط§ظ„ط¨ط§ط¯ط¦ط©") }, modifier = Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(uLenText, {
                                    uLenText = it.filter(Char::isDigit); if (matchUserPass) pLenText = uLenText
                                }, label = { Text("ط·ظˆظ„ ط§ظ„ظ…ط³طھط®ط¯ظ…") }, modifier = Modifier.weight(1f))
                                if (credMode == "ط§ط³ظ… ظ…ط³طھط®ط¯ظ… ظˆظƒظ„ظ…ط© ظ…ط±ظˆط±") {
                                    OutlinedTextField(pLenText, { pLenText = it.filter(Char::isDigit) }, label = { Text("ط·ظˆظ„ ط§ظ„ظ…ط±ظˆط±") }, modifier = Modifier.weight(1f))
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ظ…ط·ط§ط¨ظ‚ط© ط§ظ„ط§ط³ظ… ظˆظƒظ„ظ…ط© ط§ظ„ظ…ط±ظˆط±", fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary)
                                Switch(checked = matchUserPass, onCheckedChange = { matchUserPass = it; if (it) pLenText = uLenText })
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ط§ظ„ط±ط¨ط· ط¹ظ†ط¯ ط£ظˆظ„ ط§ط³طھط®ط¯ط§ظ… (MAC)", fontWeight = FontWeight.Bold, color = if (sharedUsers > 1) Color.Gray else DiaColors.TextPrimary)
                                Switch(checked = bindOnFirstUse, enabled = sharedUsers == 1, onCheckedChange = {
                                    bindOnFirstUse = it; if (it) sharedUsers = 1
                                })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ط¹ط¯ط¯ ط§ظ„ظ…ط³طھط®ط¯ظ…ظٹظ† ط§ظ„ظ…طھط²ط§ظ…ظ†ظٹظ†: $sharedUsers", fontWeight = FontWeight.Bold, color = if (bindOnFirstUse) Color.Gray else DiaColors.TextPrimary)
                                Row {
                                    OutlinedButton(enabled = !bindOnFirstUse && sharedUsers > 1, onClick = { sharedUsers-- }) { Text("-") }
                                    Spacer(Modifier.width(4.dp))
                                    OutlinedButton(enabled = !bindOnFirstUse && sharedUsers < 10, onClick = { sharedUsers++ }) { Text("+") }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { generateSafeUniqueCards() }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Navy), modifier = Modifier.weight(1f)) {
                                    Text("طھظˆظ„ظٹط¯ ط¨ط¯ظˆظ† طھظƒط±ط§ط±", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    enabled = rows.isNotEmpty() && !adding,
                                    onClick = {
                                        scope.launch {
                                            adding = true; cancelRequested = false
                                            sessionService.startForegroundOperation("ط¬ط§ط±ظٹ ط¥ط¶ط§ظپط© ${rows.size} ظƒط±طھ...")
                                            try {
                                                val pending = rows.mapIndexedNotNull { idx, r -> if (r.status != "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط©") idx to r else null }
                                                val triples = pending.map { (_, r) ->
                                                    Triple(r.username, r.password, if (!r.posName.isNullOrBlank()) "POS:${r.posName}" else "")
                                                }
                                                routerRepo.addUmVouchersSequentially(
                                                    customer = vm.currentCustomer,
                                                    profileName = selectedProfile,
                                                    vouchers = triples,
                                                    sharedUsers = sharedUsers,
                                                    bindOnFirstUse = bindOnFirstUse,
                                                    isCancelled = { cancelRequested },
                                                    onStep = { step ->
                                                        if (step.succeeded) {
                                                            val origIndex = pending[step.processedCount - 1].first
                                                            rows = rows.toMutableList().also { list ->
                                                                list[origIndex] = list[origIndex].copy(status = "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط©")
                                                            }
                                                            progressText = "ط£ظڈط¶ظٹظپ ${step.processedCount} / ${step.totalCount}"
                                                            sessionService.updateNotification(progressText)
                                                        }
                                                    }
                                                )
                                                vm.umUsers = routerRepo.fetchUmUsers()
                                            } catch (e: Exception) {
                                                progressText = "طھظˆظ‚ظپ ط§ظ„طھط³ظ„ط³ظ„: ${e.message}"
                                            } finally {
                                                sessionService.releaseOperationLock()
                                                adding = false
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Coral),
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (adding) "ط¬ط§ط±ظٹ ط§ظ„ط¥ط¶ط§ظپط©..." else "ط¥ط¶ط§ظپط© ظ…طھط³ظ„ط³ظ„ط©", fontWeight = FontWeight.Bold) }
                            }

                            if (adding) {
                                Button(onClick = { cancelRequested = true }, colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Red), modifier = Modifier.fillMaxWidth()) {
                                    Text("ط¥ظٹظ‚ط§ظپ ط§ظ„ط¥ط¶ط§ظپط© ط¹ظ†ط¯ ط§ظ„ظƒط±طھ ط§ظ„ط­ط§ظ„ظٹ")
                                }
                            }
                            if (progressText.isNotBlank()) Text(progressText, fontWeight = FontWeight.Bold, color = DiaColors.Navy, fontSize = 12.sp)

                            val allAdded = rows.isNotEmpty() && rows.all { it.status == "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط©" }
                            Button(
                                enabled = allAdded,
                                onClick = {
                                    vm.pendingPrintVouchers = rows.map { PrintableVoucher(it.username, it.password, it.profile, it.posName) }
                                    vm.pendingPrintProfile = selectedProfile
                                    vm.pendingPrintPrefix = prefixText.trim()
                                    vm.pendingPrintHasPos = selectedPos != null
                                    onGoPrint()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DiaColors.Green),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("ظ…ط¹ط§ظٹظ†ط© ظˆط·ط¨ط§ط¹ط© ط§ظ„ط¯ظپط¹ط© PDF (${rows.count { it.status == "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط©" }}/${rows.size})") }
                        }
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth().background(DiaColors.Navy).padding(8.dp)) {
                        Text("#", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp), fontSize = 12.sp)
                        Text("ط§ظ„ظ…ط³طھط®ط¯ظ…", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text("ط§ظ„ظ…ط±ظˆط±", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text("ط§ظ„ط¨ط§ظ‚ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp), fontSize = 12.sp)
                        Text("ط§ظ„ط­ط§ظ„ط©", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.width(78.dp), fontSize = 12.sp)
                    }
                }

                itemsIndexed(rows) { idx, r ->
                    Row(
                        Modifier.fillMaxWidth().background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC)).padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${idx + 1}", fontWeight = FontWeight.Bold, color = DiaColors.TextSecondary, modifier = Modifier.width(32.dp), fontSize = 12.sp)
                        Text(r.username, fontWeight = FontWeight.ExtraBold, color = DiaColors.TextPrimary, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text(r.password, fontWeight = FontWeight.Bold, color = DiaColors.TextPrimary, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text(r.profile, fontWeight = FontWeight.Bold, color = DiaColors.Navy, modifier = Modifier.width(52.dp), fontSize = 12.sp)
                        Text(r.status, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = if (r.status == "طھظ…طھ ط§ظ„ط¥ط¶ط§ظپط©") DiaColors.Green else DiaColors.Red, modifier = Modifier.width(78.dp))
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }, containerColor = DiaColors.Navy) { Text("â–²", color = Color.White) }
            SmallFloatingActionButton(onClick = { scope.launch { if (rows.isNotEmpty()) listState.animateScrollToItem(rows.size) } }, containerColor = DiaColors.Navy) { Text("â–¼", color = Color.White) }
        }
    }
}