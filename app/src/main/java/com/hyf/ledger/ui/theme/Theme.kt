package com.hyf.ledger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * The app's palette intentionally stays close to iOS' light surfaces.  The
 * extra warm/cool tones are used by the shared neumorphic surfaces so every
 * screen has the same soft depth instead of inventing a different shadow.
 */
val BrandBlue = Color(0xFF007AFF)
val AccentOrange = Color(0xFFFF9500)
val ExpenseRed = Color(0xFFE45C63)
val IncomeGreen = Color(0xFF36A269)
val MutedGray = Color(0xFF8B919B)
val TextPrimary = Color(0xFF20242B)
val TextSecondary = Color(0xFF68717E)
val BgGray = Color(0xFFF5F5F7)
val CardWhite = Color(0xFFFFFFFF)
val SurfaceGray = Color(0xFFF1F1F4)
val CoolShadow = Color(0xFFE4E6EB)
val WarmShadow = Color(0xFFD9D9DE)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    background = BgGray,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFE9EDF2),
    onSurfaceVariant = TextSecondary,
    secondary = AccentOrange,
    onSecondary = Color.White
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)
)

@Composable
fun LedgerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}
