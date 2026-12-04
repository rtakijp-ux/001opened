package com.okamejiiya.kotsukotsu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.okamejiiya.kotsukotsu.domain.DarkMode
import com.okamejiiya.kotsukotsu.domain.ThemeColor

/** Seed colors per theme: primary (light), primary (dark), accent. */
private data class Seed(val light: Long, val dark: Long, val accent: Long, val tintLight: Long, val tintDark: Long)

private fun seed(t: ThemeColor): Seed = when (t) {
    ThemeColor.MATCHA -> Seed(0xFF2E7D5B, 0xFF8ED6B2, 0xFFE0703A, 0xFFCDEBDB, 0xFF1E5A40)
    ThemeColor.SAKURA -> Seed(0xFFC2416B, 0xFFFFB0C8, 0xFF7A9E3B, 0xFFFFD9E3, 0xFF7A2443)
    ThemeColor.OCEAN -> Seed(0xFF1F6FB2, 0xFF9CCBFF, 0xFFF2A541, 0xFFD3E4FF, 0xFF0F4A80)
    ThemeColor.SUNSET -> Seed(0xFFC8501E, 0xFFFFB590, 0xFF5B6CC4, 0xFFFFDBCC, 0xFF7E2E0B)
    ThemeColor.LAVENDER -> Seed(0xFF6B4FB0, 0xFFCFBCFF, 0xFF3E9A8A, 0xFFE9DDFF, 0xFF4A338A)
    ThemeColor.MONO -> Seed(0xFF3D3D3D, 0xFFD6D6D6, 0xFF8A8A8A, 0xFFE4E4E4, 0xFF454545)
}

fun themeSwatch(t: ThemeColor): Color = Color(seed(t).light)

private fun light(s: Seed): ColorScheme = lightColorScheme(
    primary = Color(s.light),
    onPrimary = Color.White,
    primaryContainer = Color(s.tintLight),
    onPrimaryContainer = Color(0xFF1A1C1A),
    secondary = Color(s.accent),
    secondaryContainer = Color(s.accent).copy(alpha = 0.25f),
    background = Color(0xFFFAFAF7),
    surface = Color(0xFFFAFAF7),
    surfaceVariant = Color(0xFFE5E8E2),
    surfaceContainer = Color(0xFFF0F2ED),
    surfaceContainerHigh = Color(0xFFE9ECE6),
)

private fun dark(s: Seed): ColorScheme = darkColorScheme(
    primary = Color(s.dark),
    onPrimary = Color(0xFF101410),
    primaryContainer = Color(s.tintDark),
    onPrimaryContainer = Color(0xFFF0F0F0),
    secondary = Color(s.accent),
    secondaryContainer = Color(s.accent).copy(alpha = 0.35f),
    background = Color(0xFF121411),
    surface = Color(0xFF121411),
    surfaceVariant = Color(0xFF3F4643),
    surfaceContainer = Color(0xFF1C1F1C),
    surfaceContainerHigh = Color(0xFF262A26),
)

@Composable
fun KotsuTheme(theme: ThemeColor = ThemeColor.MATCHA, darkMode: DarkMode = DarkMode.SYSTEM, content: @Composable () -> Unit) {
    val isDark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val s = seed(theme)
    MaterialTheme(colorScheme = if (isDark) dark(s) else light(s), content = content)
}
