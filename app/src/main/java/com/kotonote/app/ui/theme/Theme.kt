package com.kotonote.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = IndigoInk,
    onPrimary = OnIndigoInk,
    primaryContainer = IndigoInkContainer,
    onPrimaryContainer = OnIndigoInkContainer,
    secondary = VermilionAccent,
    onSecondary = OnVermilionAccent,
    secondaryContainer = VermilionContainer,
    onSecondaryContainer = OnVermilionContainer,
    error = VermilionAccent,
    onError = OnVermilionAccent,
    errorContainer = VermilionContainer,
    onErrorContainer = OnVermilionContainer,
    background = WashiBackground,
    onBackground = SumiInk,
    surface = WashiSurface,
    onSurface = SumiInk,
    surfaceVariant = WashiSurfaceVariant,
    onSurfaceVariant = SumiInkMuted,
    outline = WashiOutline,
    outlineVariant = WashiOutlineVariant,
    surfaceContainerLowest = WashiCard,
    surfaceContainerLow = WashiCard,
    surfaceContainer = WashiSurfaceVariant,
    surfaceContainerHigh = WashiSurfaceHigh
)

private val DarkColorScheme = darkColorScheme(
    primary = IndigoMoonlight,
    onPrimary = OnIndigoMoonlight,
    primaryContainer = IndigoMoonlightContainer,
    onPrimaryContainer = OnIndigoMoonlightContainer,
    secondary = VermilionWarm,
    onSecondary = OnVermilionWarm,
    secondaryContainer = VermilionWarmContainer,
    onSecondaryContainer = OnVermilionWarmContainer,
    error = VermilionWarm,
    onError = OnVermilionWarm,
    errorContainer = VermilionWarmContainer,
    onErrorContainer = OnVermilionWarmContainer,
    background = SumiBackground,
    onBackground = WashiInkLight,
    surface = SumiSurface,
    onSurface = WashiInkLight,
    surfaceVariant = SumiSurfaceVariant,
    onSurfaceVariant = WashiInkMuted,
    outline = SumiOutline,
    outlineVariant = SumiOutlineVariant,
    surfaceContainerLowest = SumiCard,
    surfaceContainerLow = SumiCard,
    surfaceContainer = SumiSurfaceVariant,
    surfaceContainerHigh = SumiSurfaceHigh
)

@Composable
fun KotoNoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KotoNoteTypography,
        content = content
    )
}
