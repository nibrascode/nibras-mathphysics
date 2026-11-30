package com.nibrascode.mathphysics.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nibrascode.mathphysics.data.ThemeMode

val Navy = Color(0xFF0E1B3D)
val Gold = Color(0xFFE0A526)
val SkyBlue = Color(0xFF3D8BFD)

private val Light = lightColorScheme(
    primary = Color(0xFF1F3C88), onPrimary = Color.White, primaryContainer = Color(0xFFDCE4FF), onPrimaryContainer = Navy,
    secondary = Color(0xFF9A6B00), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE6B0), onSecondaryContainer = Color(0xFF2E1F00),
    tertiary = Color(0xFF00696D), tertiaryContainer = Color(0xFFB4F0F2),
    background = Color(0xFFF8F9FD), surface = Color(0xFFF8F9FD), surfaceVariant = Color(0xFFE2E5F0)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFB4C5FF), onPrimary = Color(0xFF0B2464), primaryContainer = Color(0xFF263F8A), onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Gold, onSecondary = Color(0xFF3F2C00), secondaryContainer = Color(0xFF5A4100), onSecondaryContainer = Color(0xFFFFE6B0),
    tertiary = Color(0xFF7FD6DA), tertiaryContainer = Color(0xFF004F53),
    background = Color(0xFF0B1226), surface = Color(0xFF0B1226), surfaceVariant = Color(0xFF283048)
)

@Composable
fun NibrasTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
