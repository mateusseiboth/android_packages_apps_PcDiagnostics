package org.lineageos.pcdiagnostics.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/** A test state's container and the color drawn on it. */
data class StateColors(val container: Color, val onContainer: Color)

data class StatePalette(
    val success: StateColors,
    val failure: StateColors,
    val warning: StateColors,
    val inactive: StateColors,
    val progress: StateColors,
)

/**
 * Green for a passed test in the tone of the scheme's containers (light: a pale container, dark: a deep one),
 * pulled a little toward the primary container so it sits with the wallpaper colors. The scheme has no green
 * of its own, and pass and fail must read apart at a glance.
 */
private val SUCCESS_TONES = mapOf(
    false to StateColors(Color.hsl(145f, 0.55f, 0.86f), Color.hsl(150f, 1f, 0.17f)),
    true to StateColors(Color.hsl(145f, 0.35f, 0.21f), Color.hsl(145f, 0.70f, 0.76f)),
)
private const val SUCCESS_BLEND = 0.18f

/** The states' colors from the scheme: failures on the error container, warnings on the tertiary one. */
private fun buildStates(scheme: ColorScheme, isDark: Boolean): StatePalette {
    val green = SUCCESS_TONES.getValue(isDark)
    return StatePalette(
        success = StateColors(
            lerp(green.container, scheme.primaryContainer, SUCCESS_BLEND),
            lerp(green.onContainer, scheme.onPrimaryContainer, SUCCESS_BLEND),
        ),
        failure = StateColors(scheme.errorContainer, scheme.onErrorContainer),
        warning = StateColors(scheme.tertiaryContainer, scheme.onTertiaryContainer),
        inactive = StateColors(scheme.surfaceContainerHighest, scheme.onSurfaceVariant),
        progress = StateColors(scheme.primaryContainer, scheme.onPrimaryContainer),
    )
}

val LocalStatePalette = staticCompositionLocalOf<StatePalette> { error("No DiagnosticsTheme") }

/** The system's wallpaper colors, light or dark with the system setting. */
private val SCHEMES: Map<Boolean, (Context) -> ColorScheme> = mapOf(
    false to ::dynamicLightColorScheme,
    true to ::dynamicDarkColorScheme,
)

@Composable
fun DiagnosticsTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val scheme = SCHEMES.getValue(isDark)(LocalContext.current)
    // Text and icons outside a Surface take LocalContentColor, black by default: onSurface keeps them readable
    // in the dark theme too, as in Files.
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalStatePalette provides buildStates(scheme, isDark),
            LocalContentColor provides scheme.onSurface,
            content = content,
        )
    }
}
