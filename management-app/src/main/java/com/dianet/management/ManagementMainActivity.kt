package com.dianet.management

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dianet.core.db.CoreRepository

class ManagementMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = CoreRepository(this)
        setContent {
            var batchCount by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) { batchCount = repo.readSharedBatchesCountSafely() }
            MaterialTheme {
                Column(Modifier.fillMaxSize().padding(20.dp)) {
                    Text("طھط·ط¨ظٹظ‚ ط§ظ„ط¥ط¯ط§ط±ط© (Management App)", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("ظٹط¹ظ…ظ„ ط¨ط´ظƒظ„ ظ…ط³طھظ‚ظ„ 100% â€” ط§ظ„ط¯ظپط¹ط§طھ ط§ظ„ظ…ظ‚ط±ظˆط،ط© ظ…ظ† Core Database: $batchCount")
                }
            }
        }
    }
}