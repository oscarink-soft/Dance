package com.disisot.app.ui.practice

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.model.Skeleton
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.ViewportMapper
import kotlin.math.hypot

/**
 * Esqueleto del usuario sobre la cámara. [pose] se lee al dibujar, así que un cuadro nuevo solo
 * vuelve a pintar el lienzo, sin recomponer la pantalla.
 */
@Composable
fun SkeletonOverlay(
    pose: () -> DetectedPose?,
    color: Color,
    outline: Color,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val current = pose() ?: return@Canvas
        drawDetectedPose(current, color, outline, mirrored)
    }
}

/**
 * Silueta del instructor: trazos anchos y opacos en una capa aparte que luego se vuelve
 * translúcida entera. Así las uniones no se ven más claras donde se cruzan los trazos.
 * Se dibuja debajo del esqueleto del usuario.
 */
@Composable
fun GhostOverlay(
    ghost: () -> DetectedPose?,
    color: Color,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier.graphicsLayer {
            alpha = color.alpha
            compositingStrategy = CompositingStrategy.Offscreen
        },
    ) {
        val current = ghost() ?: return@Canvas
        drawDetectedPose(current, color.copy(alpha = 1f), outline = null, mirrored = mirrored, widthScale = GHOST_WIDTH)
    }
}

private const val MIN_VISIBILITY = 0.5f

/** La silueta es más ancha que el esqueleto: se lee como un cuerpo, no como líneas. */
private const val GHOST_WIDTH = 2.6f

/**
 * Dibuja una pose con el mismo recorte y espejo que la vista previa. [outline]: contorno oscuro
 * para leer el trazo sobre fondos claros (null = sin contorno). [widthScale] engrosa el trazo.
 */
fun DrawScope.drawDetectedPose(
    pose: DetectedPose,
    color: Color,
    outline: Color?,
    mirrored: Boolean,
    widthScale: Float = 1f,
) {
    val mapper = ViewportMapper(pose.imageWidth, pose.imageHeight, size.width, size.height, mirrored)
    fun point(landmark: PoseLandmark): Offset {
        val l = pose[landmark]
        val p = mapper.toView(l.x, l.y)
        return Offset(p.x, p.y)
    }
    fun visible(landmark: PoseLandmark) = pose[landmark].visibility >= MIN_VISIBILITY

    // Grosor proporcional al ancho de hombros, para que se lea igual cerca o lejos.
    val shoulders = hypot(
        point(PoseLandmark.LEFT_SHOULDER).x - point(PoseLandmark.RIGHT_SHOULDER).x,
        point(PoseLandmark.LEFT_SHOULDER).y - point(PoseLandmark.RIGHT_SHOULDER).y,
    )
    val stroke = (shoulders * 0.09f).coerceIn(4.dp.toPx(), 14.dp.toPx()) * widthScale
    val outlineStroke = stroke + 3.dp.toPx()

    val bones = Skeleton.bones.filter { visible(it.from) && visible(it.to) }
    // Primero el contorno oscuro de todo el cuerpo, luego el color: así se ve sobre fondos claros.
    if (outline != null) {
        for (bone in bones) {
            drawLine(outline, point(bone.from), point(bone.to), strokeWidth = outlineStroke, cap = StrokeCap.Round)
        }
    }
    for (bone in bones) {
        drawLine(color, point(bone.from), point(bone.to), strokeWidth = stroke, cap = StrokeCap.Round)
    }

    // Cabeza: un aro (no un círculo lleno) para no tapar la cara.
    if (visible(PoseLandmark.NOSE) && visible(PoseLandmark.LEFT_EAR) && visible(PoseLandmark.RIGHT_EAR)) {
        val leftEar = point(PoseLandmark.LEFT_EAR)
        val rightEar = point(PoseLandmark.RIGHT_EAR)
        val nose = point(PoseLandmark.NOSE)
        val center = Offset((leftEar.x + rightEar.x + nose.x) / 3f, (leftEar.y + rightEar.y + nose.y) / 3f)
        val ring = stroke * 0.6f
        val radius = (hypot(leftEar.x - rightEar.x, leftEar.y - rightEar.y) * 0.75f).coerceAtLeast(stroke * 2f / widthScale)
        if (outline != null) drawCircle(outline, radius = radius, center = center, style = Stroke(ring + 3.dp.toPx()))
        drawCircle(color, radius = radius, center = center, style = Stroke(ring))
    }
}
