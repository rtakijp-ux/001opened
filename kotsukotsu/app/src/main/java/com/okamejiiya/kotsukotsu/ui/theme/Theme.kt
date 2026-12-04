package com.okamejiiya.kotsukotsu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2E7D5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDB),
    onPrimaryContainer = Color(0xFF0B2E1F),
    secondary = Color(0xFFE0703A),
    secondaryContainer = Color(0xFFFFDCC8),
    background = Color(0xFFFAFAF5),
    surface = Color(0xFFFAFAF5),
    surfaceVariant = Color(0xFFE6EAE3),
    surfaceContainer = Color(0xFFF0F2EC),
    surfaceContainerHigh = Color(0xFFEAEDE6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8ED6B2),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF1E5A40),
    onPrimaryContainer = Color(0xFFCDEBDB),
    secondary = Color(0xFFFFB68F),
    secondaryContainer = Color(0xFF6B3A1E),
    background = Color(0xFF121411),
    surface = Color(0xFF121411),
    surfaceVariant = Color(0xFF3F4943),
    surfaceContainer = Color(0xFF1C1F1B),
    surfaceContainerHigh = Color(0xFF262A25),
)

@Composable
fun KotsuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
