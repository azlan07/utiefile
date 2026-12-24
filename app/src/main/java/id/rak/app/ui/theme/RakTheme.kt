package id.rak.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

enum class ThemeMode { System, Light, Dark }

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun RakTheme(
    mode: ThemeMode = ThemeMode.System,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = mode.isDark()
    val colors = when {
        !dark -> LightRak
        pureBlack -> BlackRak
        else -> DarkRak
    }
    val scheme = remember(colors) {
        (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            background = colors.ground,
            onBackground = colors.ink,
            surface = colors.surface,
            onSurface = colors.ink,
            surfaceVariant = colors.surfaceHigh,
            onSurfaceVariant = colors.inkMuted,
            surfaceContainerLow = colors.surface,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surfaceHigh,
            surfaceContainerHighest = colors.surfaceHigh,
            secondaryContainer = colors.selected,
            onSecondaryContainer = colors.ink,
            outline = colors.inkMuted,
            outlineVariant = colors.line,
            scrim = Color(0xFF081417),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = RakTypography) {
        CompositionLocalProvider(
            LocalRakColors provides colors,
            LocalContentColor provides colors.ink,
            content = content,
        )
    }
}
