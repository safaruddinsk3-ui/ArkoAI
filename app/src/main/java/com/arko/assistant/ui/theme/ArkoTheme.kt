package com.arko.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ArkoColors {
    val DeepObsidian = Color(0xFF050812)
    val HudSurface = Color(0xFF0C1222)
    val HudCard = Color(0xFF121B31)
    val HudCardElevated = Color(0xFF192440)
    val BorderGlow = Color(0xFF23335A)

    val CyanPlasma = Color(0xFF22D3EE)
    val EmeraldPulse = Color(0xFF34D399)
    val VioletNova = Color(0xFFA78BFA)
    val AmberTool = Color(0xFFFBBF24)
    val CrimsonAlert = Color(0xFFF87171)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val ArkoDarkColorScheme = darkColorScheme(
    primary = ArkoColors.CyanPlasma,
    onPrimary = Color(0xFF031018),
    secondary = ArkoColors.EmeraldPulse,
    onSecondary = Color(0xFF031A12),
    tertiary = ArkoColors.VioletNova,
    onTertiary = Color(0xFF160B2E),
    background = ArkoColors.DeepObsidian,
    onBackground = ArkoColors.TextPrimary,
    surface = ArkoColors.HudSurface,
    onSurface = ArkoColors.TextPrimary,
    surfaceVariant = ArkoColors.HudCard,
    onSurfaceVariant = ArkoColors.TextSecondary,
    outline = ArkoColors.BorderGlow,
    error = ArkoColors.CrimsonAlert,
    onError = Color(0xFF2A0808)
)

private val ArkoTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 0.5.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun ArkoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArkoDarkColorScheme,
        typography = ArkoTypography,
        content = content
    )
}
