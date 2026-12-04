package com.disisot.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Paleta "Mango y Caribe".
internal object MangoPalette {
    // Claro (principal)
    val LightBackground = Color(0xFFFFF8EF)
    val LightInk = Color(0xFF1F1A16)
    val LightMuted = Color(0xFF6A6058)
    val LightLine = Color(0xFFEDE1D2)
    val LightSurfaceVariant = Color(0xFFF7EBDC)
    val Mango = Color(0xFFF07A1E) // rellenos, con texto oscuro (6.2:1)
    val MangoText = Color(0xFFB54708) // texto de marca sobre fondo claro (5.2:1)
    val Caribe = Color(0xFF0B6E69)

    // Oscuro (segunda opción)
    val DarkBackground = Color(0xFF101413)
    val DarkInk = Color(0xFFF1EFE9)
    val DarkMuted = Color(0xFFA9AFAA)
    val DarkLine = Color(0xFF232B29)
    val DarkSurfaceVariant = Color(0xFF1A201F)
    val MangoDark = Color(0xFFFF9442)
    val MangoTextDark = Color(0xFFFF9A4D)
    val OnMangoDark = Color(0xFF1A0E04)
    val CaribeDark = Color(0xFF4FC2B6)

    // Retroalimentación sobre la cámara (iguales en ambos temas, independientes de la marca).
    val FeedbackGood = Color(0xFF1FB58F)
    val FeedbackClose = Color(0xFFFFC233)
    val FeedbackOff = Color(0xFFF0447A)
    val Ghost = Color(0x80FFFFFF) // la transparencia se aplica a toda la silueta
    val Outline = Color(0x99000000)
}

/** Colores propios de Dance que Material 3 no cubre. */
@Immutable
data class DanceColors(
    /** Color de marca usado como texto (números, etiquetas). */
    val brandText: Color,
    /** Contrapunto frío (Caribe). */
    val accent: Color,
    /** Líneas divisorias. */
    val line: Color,
    /** Texto secundario. */
    val muted: Color,
    val feedbackGood: Color,
    val feedbackClose: Color,
    val feedbackOff: Color,
    /** Silueta guía del instructor sobre la cámara. */
    val ghost: Color,
    /** Contorno oscuro para trazos sobre la cámara. */
    val overlayOutline: Color,
    val isDark: Boolean,
)

internal val LightDanceColors = DanceColors(
    brandText = MangoPalette.MangoText,
    accent = MangoPalette.Caribe,
    line = MangoPalette.LightLine,
    muted = MangoPalette.LightMuted,
    feedbackGood = MangoPalette.FeedbackGood,
    feedbackClose = MangoPalette.FeedbackClose,
    feedbackOff = MangoPalette.FeedbackOff,
    ghost = MangoPalette.Ghost,
    overlayOutline = MangoPalette.Outline,
    isDark = false,
)

internal val DarkDanceColors = LightDanceColors.copy(
    brandText = MangoPalette.MangoTextDark,
    accent = MangoPalette.CaribeDark,
    line = MangoPalette.DarkLine,
    muted = MangoPalette.DarkMuted,
    isDark = true,
)

val LocalDanceColors = staticCompositionLocalOf { LightDanceColors }
