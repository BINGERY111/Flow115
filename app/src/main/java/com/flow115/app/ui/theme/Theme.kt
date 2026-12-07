package com.flow115.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object FlowColors {
    val BgDeep = Color(0xFF080A10)
    val BgSurface = Color(0xFF10131D)
    val BgCard = Color(0xFF161A28)
    val BgElevated = Color(0xFF1E2438)
    val GlassBg = Color(0xCC131726)
    val GlassBorder = Color(0x26FFFFFF)
    val Hairline = Color(0x18FFFFFF)

    val Cyan = Color(0xFF38BDF8)
    val Indigo = Color(0xFF818CF8)
    val Gold = Color(0xFFFBBF24)
    val Rose = Color(0xFFFB7185)
    val Emerald = Color(0xFF34D399)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val BrandGradient = Brush.horizontalGradient(listOf(Cyan, Indigo))
    val BrandDiagonal = Brush.linearGradient(listOf(Cyan, Indigo))
}

private val FlowDarkScheme = darkColorScheme(
    primary = FlowColors.Cyan,
    onPrimary = Color(0xFF04131E),
    secondary = FlowColors.Indigo,
    onSecondary = Color(0xFF0D0F24),
    tertiary = FlowColors.Gold,
    background = FlowColors.BgDeep,
    onBackground = FlowColors.TextPrimary,
    surface = FlowColors.BgSurface,
    onSurface = FlowColors.TextPrimary,
    surfaceVariant = FlowColors.BgCard,
    onSurfaceVariant = FlowColors.TextSecondary,
    outline = FlowColors.GlassBorder,
    error = FlowColors.Rose
)

private val FlowTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun Flow115Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FlowDarkScheme,
        typography = FlowTypography,
        content = content
    )
}
