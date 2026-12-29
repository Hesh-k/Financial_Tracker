package com.financialtracker.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Neutral surfaces with one accent, so that colour always means something:
// the accent marks actions and money in, and the error colour marks problems.

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E8E0),
    onPrimaryContainer = Color(0xFF08382D),
    secondary = Color(0xFF0F5C4A),
    secondaryContainer = Color(0xFFD3E8E0),
    onSecondaryContainer = Color(0xFF08382D),
    tertiaryContainer = Color(0xFFD3E8E0),
    onTertiaryContainer = Color(0xFF08382D),
    background = Color(0xFFF5F7F7),
    onBackground = Color(0xFF16201E),
    surface = Color(0xFFF5F7F7),
    onSurface = Color(0xFF16201E),
    onSurfaceVariant = Color(0xFF52605C),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE8EDEC),
    outline = Color(0xFF7A8985),
    outlineVariant = Color(0xFFD9E0DE),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5C120D),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FCDB5),
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF1D4A3E),
    onPrimaryContainer = Color(0xFFCDEBE0),
    secondary = Color(0xFF7FCDB5),
    secondaryContainer = Color(0xFF1D4A3E),
    onSecondaryContainer = Color(0xFFCDEBE0),
    tertiaryContainer = Color(0xFF1D4A3E),
    onTertiaryContainer = Color(0xFFCDEBE0),
    background = Color(0xFF0E1412),
    onBackground = Color(0xFFE4EAE8),
    surface = Color(0xFF0E1412),
    onSurface = Color(0xFFE4EAE8),
    onSurfaceVariant = Color(0xFFA5B3AE),
    surfaceContainerLow = Color(0xFF18201E),
    surfaceContainer = Color(0xFF18201E),
    surfaceContainerHigh = Color(0xFF1F2926),
    surfaceContainerHighest = Color(0xFF2A3532),
    outline = Color(0xFF7D8C87),
    outlineVariant = Color(0xFF2E3A37),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF5C1A16),
    onErrorContainer = Color(0xFFF9DEDC),
)

// Four sizes and two weights. Digits share one width so that amounts line up.
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFeatureSettings = "tnum")

private val Hero = style(36, 44, FontWeight.Medium)
private val Title = style(20, 28, FontWeight.Medium)
private val Body = style(16, 24)
private val BodyStrong = style(16, 24, FontWeight.Medium)
private val Small = style(13, 20)

private val AppTypography = Typography(
    displaySmall = Hero, headlineLarge = Hero, headlineMedium = Hero,
    headlineSmall = Title, titleLarge = Title,
    titleMedium = BodyStrong, titleSmall = BodyStrong,
    bodyLarge = Body, bodyMedium = Body, bodySmall = Small,
    labelLarge = BodyStrong, labelMedium = Small, labelSmall = Small,
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        content = content,
    )
}
