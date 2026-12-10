package com.nibrascode.mathphysics.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.nibrascode.mathphysics.data.ThemeMode

val Navy = Color(0xFF0E1B3D)
val Gold = Color(0xFFE0A526)
val SkyBlue = Color(0xFF3D8BFD)

/**
 * Full light scheme. Every role is set explicitly (including the surface-container tones used by cards, sheets, the
 * navigation bar and the 3D backdrop) so no Material baseline purple shows through.
 */
internal val LightScheme = lightColorScheme(
    primary = Color(0xFF1F3C88), onPrimary = Color.White, primaryContainer = Color(0xFFDCE4FF), onPrimaryContainer = Navy,
    inversePrimary = Color(0xFFB4C5FF),
    secondary = Color(0xFF9A6B00), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE6B0), onSecondaryContainer = Color(0xFF2E1F00),
    tertiary = Color(0xFF00696D), onTertiary = Color.White, tertiaryContainer = Color(0xFFB4F0F2), onTertiaryContainer = Color(0xFF002021),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F9FD), onBackground = Color(0xFF191C22),
    surface = Color(0xFFF8F9FD), onSurface = Color(0xFF191C22), surfaceVariant = Color(0xFFE2E5F0), onSurfaceVariant = Color(0xFF44474F),
    surfaceTint = Color(0xFF1F3C88), inverseSurface = Color(0xFF2E3037), inverseOnSurface = Color(0xFFF0F0F7),
    outline = Color(0xFF757780), outlineVariant = Color(0xFFC5C6D0), scrim = Color.Black,
    surfaceBright = Color(0xFFF8F9FD), surfaceDim = Color(0xFFD8D9E0),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F3FA), surfaceContainer = Color(0xFFECEDF4),
    surfaceContainerHigh = Color(0xFFE6E8EF), surfaceContainerHighest = Color(0xFFE1E2E9),
)

/** Full dark scheme on the app's navy (matches the splash screen). */
internal val DarkScheme = darkColorScheme(
    primary = Color(0xFFB4C5FF), onPrimary = Color(0xFF0B2464), primaryContainer = Color(0xFF263F8A), onPrimaryContainer = Color(0xFFDCE4FF),
    inversePrimary = Color(0xFF1F3C88),
    secondary = Gold, onSecondary = Color(0xFF3F2C00), secondaryContainer = Color(0xFF5A4100), onSecondaryContainer = Color(0xFFFFE6B0),
    tertiary = Color(0xFF7FD6DA), onTertiary = Color(0xFF003739), tertiaryContainer = Color(0xFF004F53), onTertiaryContainer = Color(0xFFB4F0F2),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0B1226), onBackground = Color(0xFFE2E4EE),
    surface = Color(0xFF0B1226), onSurface = Color(0xFFE2E4EE), surfaceVariant = Color(0xFF283048), onSurfaceVariant = Color(0xFFC3C7D6),
    surfaceTint = Color(0xFFB4C5FF), inverseSurface = Color(0xFFE2E4EE), inverseOnSurface = Color(0xFF242A3B),
    outline = Color(0xFF8D91A0), outlineVariant = Color(0xFF41475A), scrim = Color.Black,
    surfaceBright = Color(0xFF2C3450), surfaceDim = Color(0xFF0B1226),
    surfaceContainerLowest = Color(0xFF070C1B), surfaceContainerLow = Color(0xFF111A31), surfaceContainer = Color(0xFF151F38),
    surfaceContainerHigh = Color(0xFF1D2742), surfaceContainerHighest = Color(0xFF26304D),
)

/** Dark scheme with pure-black backgrounds for OLED screens; containers stay slightly raised so cards remain visible. */
internal val BlackScheme = DarkScheme.copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0E16), surfaceContainer = Color(0xFF10141E), surfaceContainerHigh = Color(0xFF171C28),
    surfaceContainerHighest = Color(0xFF1F2532), surfaceBright = Color(0xFF262C3A), inverseOnSurface = Color(0xFF1A1E28),
)

/** True while the app is drawn with a dark scheme (manual choice or following the system). */
val LocalDarkTheme = staticCompositionLocalOf { false }

fun isDarkMode(mode: ThemeMode, systemDark: Boolean) = when (mode) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }

fun schemeFor(dark: Boolean, pureBlack: Boolean) = when { !dark -> LightScheme; pureBlack -> BlackScheme; else -> DarkScheme }

@Composable
fun NibrasTheme(mode: ThemeMode, pureBlack: Boolean = false, content: @Composable () -> Unit) {
    val dark = isDarkMode(mode, isSystemInDarkTheme())
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(colorScheme = schemeFor(dark, pureBlack), content = content)
    }
}
