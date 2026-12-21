package com.even.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class EvenExtendedColors(
    val credit: Color,
    val debit: Color,
    val warning: Color,
    val warningContainer: Color,
    val progressTrack: Color,
    val progressFill: Color,
)

private val LightExtendedColors = EvenExtendedColors(
    credit = Color(0xFF1E6B3A),
    debit = Color(0xFF122019),
    warning = Color(0xFF8A5300),
    warningContainer = Color(0xFFFFF3DC),
    progressTrack = Color(0xFFDCE2DC),
    progressFill = Color(0xFF1E6B3A), // WCAG 1.4.11 >= 3:1 on #FFFFFF (never lime on white)
)

private val DarkExtendedColors = EvenExtendedColors(
    credit = Color(0xFF7BE09B),
    debit = Color(0xFFEFF3EF),
    warning = Color(0xFFF2C166),
    warningContainer = Color(0xFF3A2A0A),
    progressTrack = Color(0xFF252E29),
    progressFill = Color(0xFF9FE870), // >= 9:1 on #161B18
)

val LocalEvenColors = staticCompositionLocalOf { LightExtendedColors }

private val EvenLightColorScheme = lightColorScheme(
    primary = Color(0xFF163300),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF9FE870),
    onSecondary = Color(0xFF163300),
    background = Color(0xFFF6F7F5),
    onBackground = Color(0xFF122019),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF122019),
    surfaceVariant = Color(0xFFEDF0EB),
    onSurfaceVariant = Color(0xFF4E5D55),
    outlineVariant = Color(0xFFDCE2DC),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEA),
)

private val EvenDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9FE870),
    onPrimary = Color(0xFF163300),
    secondary = Color(0xFF9FE870),
    onSecondary = Color(0xFF163300),
    background = Color(0xFF0F1210),
    onBackground = Color(0xFFEFF3EF),
    surface = Color(0xFF161B18),
    onSurface = Color(0xFFEFF3EF),
    surfaceVariant = Color(0xFF202723),
    onSurfaceVariant = Color(0xFF9AA7A0),
    outlineVariant = Color(0xFF252E29),
    error = Color(0xFFF29B96),
    onError = Color(0xFF410E0B),
    errorContainer = Color(0xFF3B1715),
)

private val EvenTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun EvenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) EvenDarkColorScheme else EvenLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalEvenColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = EvenTypography,
            content = content,
        )
    }
}
