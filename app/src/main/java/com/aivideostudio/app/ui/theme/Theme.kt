package com.aivideostudio.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Violet = Color(0xFF8B5CF6)
val VioletDeep = Color(0xFF6D28D9)
val Cyan = Color(0xFF22D3EE)
val Pink = Color(0xFFF472B6)
val Ink = Color(0xFF0B0B14)
val InkSurface = Color(0xFF14141F)
val InkCard = Color(0xFF1B1B2A)
val InkElevated = Color(0xFF232336)
val TextHigh = Color(0xFFF1F0F7)
val TextMid = Color(0xFFA5A3B8)
val Success = Color(0xFF34D399)
val Danger = Color(0xFFF87171)
val Warn = Color(0xFFFBBF24)

val HeroBrush = Brush.linearGradient(listOf(VioletDeep, Violet, Cyan))
val CardBrush = Brush.linearGradient(listOf(Color(0xFF201A38), Color(0xFF141422)))
val AiBrush = Brush.linearGradient(listOf(Color(0xFF3B1D6E), Color(0xFF123B52)))

private val Colors = darkColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = VioletDeep,
    onPrimaryContainer = Color.White,
    secondary = Cyan,
    onSecondary = Color(0xFF062A30),
    tertiary = Pink,
    background = Ink,
    onBackground = TextHigh,
    surface = InkSurface,
    onSurface = TextHigh,
    surfaceVariant = InkCard,
    onSurfaceVariant = TextMid,
    surfaceContainer = InkCard,
    surfaceContainerHigh = InkElevated,
    outline = Color(0xFF3A3A52),
    error = Danger,
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 23.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
)

@Composable
fun AIVideoStudioTheme(content: @Composable () -> Unit) {
    // The studio is intentionally dark-first (video editing convention).
    @Suppress("UNUSED_EXPRESSION") isSystemInDarkTheme()
    MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
}
