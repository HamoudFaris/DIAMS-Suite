package com.dianet.networkprint.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DiaColors {
    val Coral = Color(0xFFEE5A3F)
    val CoralDark = Color(0xFFD6452B)
    val Navy = Color(0xFF143A52)
    val Background = Color(0xFFF2F4F8)
    val CardBg = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF1E293B)
    val Green = Color(0xFF15803D)
    val Red = Color(0xFFB91C1C)
    val AmberBg = Color(0xFFFEF3C7)
    val AmberBorder = Color(0xFFD97706)
}

@Composable
fun DiaUmsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = DiaColors.Coral,
            secondary = DiaColors.Navy,
            background = DiaColors.Background,
            surface = DiaColors.CardBg,
            onPrimary = Color.White,
            onBackground = DiaColors.TextPrimary,
            onSurface = DiaColors.TextPrimary
        ),
        content = content
    )
}