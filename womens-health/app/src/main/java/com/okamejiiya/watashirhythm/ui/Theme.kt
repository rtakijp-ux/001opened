package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val period = Color(0xFFD9536F)
    val periodSoft = Color(0x33D9536F)
    val fertile = Color(0xFF2A9D8F)
    val fertileSoft = Color(0x262A9D8F)
    val peak = Color(0x592A9D8F)
    val ovulation = Color(0xFFE9A23B)
    val weight = Color(0xFF6C63B5)
    val warn = Color(0xFFB3541E)
}

private val Light = lightColorScheme(
    primary = Color(0xFFB0476A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E0021),
    secondary = Color(0xFF2A7F75),
    secondaryContainer = Color(0xFFCDEDE8),
    tertiary = Color(0xFF6C63B5),
    background = Color(0xFFFFFBFC),
    surface = Color(0xFFFFFBFC),
    surfaceVariant = Color(0xFFF4E6EA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB0C8),
    onPrimary = Color(0xFF5E1135),
    primaryContainer = Color(0xFF8E2F52),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFF8BD3C8),
    secondaryContainer = Color(0xFF1F4F49),
    tertiary = Color(0xFFC5C0FF),
)

@Composable
fun RhythmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
