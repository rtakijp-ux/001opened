package jp.okame.yano.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFFB4530B), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC8), onPrimaryContainer = Color(0xFF341000),
    secondary = Color(0xFF3F6A8A), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB68C), onPrimary = Color(0xFF552000),
    primaryContainer = Color(0xFF7A3A06), onPrimaryContainer = Color(0xFFFFDBC8),
    secondary = Color(0xFFA6CBEB),
)

@Composable
fun YanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
