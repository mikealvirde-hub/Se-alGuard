package com.mike.senalguard

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object SgColors {
    val Bg = Color(0xFF0B0E14)
    val Surface = Color(0xFF141923)
    val Card = Color(0xFF19202D)
    val CardAlt = Color(0xFF1E2636)
    val Border = Color(0xFF283244)
    val Mint = Color(0xFF34D399)
    val MintSoft = Color(0x2634D399)
    val Purple = Color(0xFFA78BFA)
    val PurpleSoft = Color(0x26A78BFA)
    val Amber = Color(0xFFFBBF24)
    val AmberSoft = Color(0x26FBBF24)
    val Red = Color(0xFFF87171)
    val RedSoft = Color(0x26F87171)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextMuted = Color(0xFF6B7280)
    val ConsoleBg = Color(0xFF090C12)
}

private val SgColorScheme = darkColorScheme(
    primary = SgColors.Mint,
    onPrimary = Color(0xFF052E16),
    secondary = SgColors.Purple,
    onSecondary = Color(0xFF1E1B4B),
    background = SgColors.Bg,
    onBackground = SgColors.TextPrimary,
    surface = SgColors.Surface,
    onSurface = SgColors.TextPrimary,
    surfaceVariant = SgColors.Card,
    onSurfaceVariant = SgColors.TextSecondary,
    error = SgColors.Red,
    outline = SgColors.Border
)

private val SgTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = SgColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = SgColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = SgColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        color = SgColors.TextSecondary
    )
)

private val SgShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun SignalGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SgColorScheme,
        typography = SgTypography,
        shapes = SgShapes,
        content = content
    )
}
