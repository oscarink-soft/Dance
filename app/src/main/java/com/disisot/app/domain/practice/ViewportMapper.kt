package com.disisot.app.domain.practice

import kotlin.math.max

/** Punto en píxeles de la vista. */
data class ViewPoint(val x: Float, val y: Float)

/** Rectángulo en coordenadas normalizadas de la imagen [0, 1]. */
data class NormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = NormalizedRect(0f, 0f, 1f, 1f)
    }
}

/**
 * Relaciona la imagen analizada (imageWidth × imageHeight) con la vista en pantalla, igual que la
 * vista previa de la cámara: escala para llenar (recortando lo que sobra, centrado) y, con
 * [mirrored], refleja horizontalmente como un espejo.
 */
class ViewportMapper(
    private val imageWidth: Int,
    private val imageHeight: Int,
    private val viewWidth: Float,
    private val viewHeight: Float,
    private val mirrored: Boolean,
) {
    private val scale = max(viewWidth / imageWidth, viewHeight / imageHeight)
    private val scaledWidth = imageWidth * scale
    private val scaledHeight = imageHeight * scale
    private val offsetX = (viewWidth - scaledWidth) / 2f
    private val offsetY = (viewHeight - scaledHeight) / 2f

    fun toView(x: Float, y: Float): ViewPoint {
        val px = x * scaledWidth + offsetX
        return ViewPoint(if (mirrored) viewWidth - px else px, y * scaledHeight + offsetY)
    }

    /** Parte de la imagen que queda visible en pantalla después del recorte. */
    val visibleRegion: NormalizedRect = run {
        // (a - b) en lugar de -offset: sin recorte da 0.0 y no -0.0.
        val marginX = ((scaledWidth - viewWidth) / 2f / scaledWidth).coerceIn(0f, 0.5f)
        val marginY = ((scaledHeight - viewHeight) / 2f / scaledHeight).coerceIn(0f, 0.5f)
        NormalizedRect(marginX, marginY, 1f - marginX, 1f - marginY)
    }

    /** Escala de píxeles de imagen a píxeles de vista (para grosores proporcionales). */
    val pixelScale: Float get() = scale
}
