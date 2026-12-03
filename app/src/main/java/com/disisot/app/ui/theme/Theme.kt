package com.disisot.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

private val LightScheme: ColorScheme = lightColorScheme(
    primary = MangoPalette.Mango,
    onPrimary = MangoPalette.LightInk,
    primaryContainer = MangoPalette.Mango,
    onPrimaryContainer = MangoPalette.LightInk,
    secondary = MangoPalette.Caribe,
    onSecondary = Color.White,
    tertiary = MangoPalette.Caribe,
    onTertiary = Color.White,
    background = MangoPalette.LightBackground,
    onBackground = MangoPalette.LightInk,
    surface = MangoPalette.LightBackground,
    onSurface = MangoPalette.LightInk,
    surfaceVariant = MangoPalette.LightSurfaceVariant,
    onSurfaceVariant = MangoPalette.LightMuted,
    surfaceContainerLowest = MangoPalette.LightBackground,
    surfaceContainerLow = MangoPalette.LightBackground,
    surfaceContainer = MangoPalette.LightSurfaceVariant,
    surfaceContainerHigh = MangoPalette.LightSurfaceVariant,
    surfaceContainerHighest = MangoPalette.LightSurfaceVariant,
    outline = MangoPalette.LightMuted,
    outlineVariant = MangoPalette.LightLine,
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = MangoPalette.MangoDark,
    onPrimary = MangoPalette.OnMangoDark,
    primaryContainer = MangoPalette.MangoDark,
    onPrimaryContainer = MangoPalette.OnMangoDark,
    secondary = MangoPalette.CaribeDark,
    onSecondary = Color(0xFF062B28),
    tertiary = MangoPalette.CaribeDark,
    onTertiary = Color(0xFF062B28),
    background = MangoPalette.DarkBackground,
    onBackground = MangoPalette.DarkInk,
    surface = MangoPalette.DarkBackground,
    onSurface = MangoPalette.DarkInk,
    surfaceVariant = MangoPalette.DarkSurfaceVariant,
    onSurfaceVariant = MangoPalette.DarkMuted,
    surfaceContainerLowest = MangoPalette.DarkBackground,
    surfaceContainerLow = MangoPalette.DarkBackground,
    surfaceContainer = MangoPalette.DarkSurfaceVariant,
    surfaceContainerHigh = MangoPalette.DarkSurfaceVariant,
    surfaceContainerHighest = MangoPalette.DarkSurfaceVariant,
    outline = MangoPalette.DarkMuted,
    outlineVariant = MangoPalette.DarkLine,
)

/**
 * Tema de Dance. El claro es el predeterminado; el oscuro se elige en Ajustes.
 * No sigue el tema del sistema a propósito: la persona decide.
 */
@Composable
fun DanceTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDanceColors provides if (darkTheme) DarkDanceColors else LightDanceColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = DanceTypography,
            content = content,
        )
    }
}

/** Acceso corto a los colores propios: `DanceTheme.colors.brandText`. */
object DanceTheme {
    val colors: DanceColors
        @Composable @ReadOnlyComposable
        get() = LocalDanceColors.current
}
