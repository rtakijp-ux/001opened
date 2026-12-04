package com.okamejiiya.mdnote.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import java.io.File

private val Light = lightColorScheme(
    primary = Color(0xFF2F5D8A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E4F5),
    onPrimaryContainer = Color(0xFF0D2A45),
    secondary = Color(0xFF5B6470),
    secondaryContainer = Color(0xFFE1E6EC),
    tertiary = Color(0xFF7A5A2F),
    background = Color(0xFFFBFBF9),
    surface = Color(0xFFFBFBF9),
    surfaceVariant = Color(0xFFEDEFF1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC3EC),
    onPrimary = Color(0xFF0D2A45),
    primaryContainer = Color(0xFF244A70),
    onPrimaryContainer = Color(0xFFD5E4F5),
    secondary = Color(0xFFB9C2CC),
    secondaryContainer = Color(0xFF3B444E),
    tertiary = Color(0xFFE0C08E),
    background = Color(0xFF151719),
    surface = Color(0xFF151719),
    surfaceVariant = Color(0xFF2A2D31),
)

@Composable
fun isDark(theme: Int): Boolean = when (theme) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun MdTheme(theme: Int, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isDark(theme)) Dark else Light, content = content)
}

/** Maps the settings' font keys to Compose font families. Custom fonts live in filesDir/fonts. */
object Fonts {
    private val cache = HashMap<String, FontFamily>()

    fun family(ctx: Context, key: String): FontFamily = when {
        key == "sans" -> FontFamily.SansSerif
        key == "serif" -> FontFamily.Serif
        key == "mono" -> FontFamily.Monospace
        key == "cursive" -> FontFamily.Cursive
        key.startsWith("custom:") -> cache.getOrPut(key) {
            val f = File(File(ctx.filesDir, "fonts"), key.removePrefix("custom:"))
            try {
                if (f.exists()) FontFamily(Font(f)) else FontFamily.Default
            } catch (_: Exception) {
                FontFamily.Default
            }
        }
        else -> FontFamily.Default
    }

    fun forget(key: String) {
        cache.remove(key)
    }
}
