package com.dianet.networkprint.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.networkprint.DiaUmsApp
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.runtime.OpState
import com.dianet.networkprint.runtime.friendlyMessage
import com.dianet.networkprint.ui.theme.DiaColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun rememberRuntime(): DiaRuntime = (LocalContext.current.applicationContext as DiaUmsApp).runtime

/** launch + catch everything: an unexpected error is shown, never crashes the app. */
fun CoroutineScope.launchSafe(onError: (String) -> Unit, block: suspend () -> Unit) {
    launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onError(e.friendlyMessage())
        }
    }
}

// ------------------------------------------------------------------ frames

@Composable
fun ScreenFrame(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().background(DiaColors.Background).systemBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(DiaColors.Navy).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                TextButton(onClick = onBack) { Text("→ رجوع", color = Color.White, fontWeight = FontWeight.Bold) }
            }
            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            actions()
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(10.dp), content = content)
    }
}

@Composable
fun ScrollFrame(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    ScreenFrame(title, onBack, actions) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DiaColors.CardBg),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

enum class Tone { INFO, OK, WARN, ERROR }

@Composable
fun Banner(text: String, tone: Tone = Tone.INFO, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        Tone.INFO -> Color(0xFFE0F2FE) to Color(0xFF075985)
        Tone.OK -> Color(0xFFDCFCE7) to DiaColors.Green
        Tone.WARN -> DiaColors.AmberBg to Color(0xFF92400E)
        Tone.ERROR -> Color(0xFFFEE2E2) to DiaColors.Red
    }
    Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = modifier.fillMaxWidth()) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
    }
}

// ------------------------------------------------------------------ inputs

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = if (danger) DiaColors.Red else DiaColors.Coral)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    number: Boolean = false, decimal: Boolean = false, singleLine: Boolean = true, enabled: Boolean = true
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier,
        singleLine = singleLine, enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else if (number) KeyboardType.Number else KeyboardType.Text
        )
    )
}

@Composable
fun DropdownField(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${selected.ifBlank { "—" }}  ▾", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (options.isEmpty()) DropdownMenuItem(text = { Text("لا توجد خيارات") }, onClick = { open = false })
            options.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); open = false })
            }
        }
    }
}

@Composable
fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            val on = o == selected
            Surface(
                color = if (on) DiaColors.Navy else Color.White,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, DiaColors.Navy),
                modifier = Modifier.clickable { onSelect(o) }
            ) {
                Text(o, color = if (on) Color.White else DiaColors.Navy, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String, text: String, confirmText: String, danger: Boolean = false,
    onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.ExtraBold) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = if (danger) DiaColors.Red else DiaColors.Coral, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun OpProgressCard(state: OpState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    if (!state.running && !state.finished) return
    SectionCard {
        Text(state.title, fontWeight = FontWeight.ExtraBold)
        if (state.running) {
            val f = if (state.total > 0) state.done.toFloat() / state.total else 0f
            LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
            Text("${state.done} / ${state.total}  —  ${state.message}", fontSize = 13.sp)
            Text("لا تُغلق التطبيق. العملية مستمرة حتى لو غادرت هذه الشاشة.", fontSize = 12.sp, color = DiaColors.TextSecondary)
            SecondaryButton("إيقاف بعد الكرت الحالي", onClick = onCancel)
        } else {
            Banner(state.message, if (state.error.isEmpty()) Tone.OK else Tone.WARN)
            if (state.error.isNotEmpty()) Banner(state.error, Tone.ERROR)
            SecondaryButton("تم", onClick = onDismiss)
        }
    }
}

@Composable
fun Gap(h: Int = 6) { Spacer(Modifier.height(h.dp)) }

// ------------------------------------------------------------------ formatting

fun formatBytes(b: Long): String {
    if (b <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = b.toDouble(); var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    return if (i == 0) "${b} B" else String.format(Locale.US, "%.2f %s", v, units[i])
}

fun formatDurationAr(sec: Long): String {
    if (sec <= 0) return "0"
    val d = sec / 86400; val h = (sec % 86400) / 3600; val m = (sec % 3600) / 60
    return buildString {
        if (d > 0) append("${d}ي ")
        if (h > 0) append("${h}س ")
        if (m > 0 || (d == 0L && h == 0L)) append("${m}د")
    }.trim()
}

fun formatDateTime(ms: Long?): String =
    if (ms == null || ms <= 0) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))

fun formatDay(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

/** "2026-12-18" -> start of that day (device time zone). null when the text is not a valid date. */
fun parseDayStart(text: String): Long? = try {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false; timeZone = TimeZone.getDefault() }.parse(text.trim())?.time
} catch (e: Exception) { null }

fun parseDayEnd(text: String): Long? = parseDayStart(text)?.plus(24L * 3600 * 1000 - 1)
