package dev.t3memo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Radix Colors gray scale, steps 1 to 12, plus red 11 for errors. */
data class Gray(
    val g1: Color, val g2: Color, val g3: Color, val g4: Color, val g5: Color, val g6: Color,
    val g7: Color, val g8: Color, val g9: Color, val g10: Color, val g11: Color, val g12: Color,
    val red: Color, val dark: Boolean,
)

private val Light = Gray(
    Color(0xFFFCFCFC), Color(0xFFF9F9F9), Color(0xFFF0F0F0), Color(0xFFE8E8E8), Color(0xFFE0E0E0), Color(0xFFD9D9D9),
    Color(0xFFCECECE), Color(0xFFBBBBBB), Color(0xFF8D8D8D), Color(0xFF838383), Color(0xFF646464), Color(0xFF202020),
    Color(0xFFCE2C31), false,
)

private val Dark = Gray(
    Color(0xFF111111), Color(0xFF191919), Color(0xFF222222), Color(0xFF2A2A2A), Color(0xFF313131), Color(0xFF3A3A3A),
    Color(0xFF484848), Color(0xFF606060), Color(0xFF6E6E6E), Color(0xFF7B7B7B), Color(0xFFB4B4B4), Color(0xFFEEEEEE),
    Color(0xFFFF9592), true,
)

val LocalGray = staticCompositionLocalOf { Light }

@Composable
fun AppTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val g = if (dark) Dark else Light
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = g.g12, onPrimary = g.g1, secondary = g.g11, onSecondary = g.g1,
        background = g.g1, onBackground = g.g12, surface = g.g1, onSurface = g.g12,
        surfaceVariant = g.g3, onSurfaceVariant = g.g11, surfaceContainer = g.g2,
        surfaceContainerHigh = g.g3, surfaceContainerHighest = g.g3, surfaceContainerLow = g.g2,
        outline = g.g7, outlineVariant = g.g6, error = g.red, primaryContainer = g.g4, onPrimaryContainer = g.g12,
        secondaryContainer = g.g4, onSecondaryContainer = g.g12,
    )
    CompositionLocalProvider(LocalGray provides g) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
