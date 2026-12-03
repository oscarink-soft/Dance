package com.disisot.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.model.Skeleton
import kotlin.math.hypot

/**
 * Dibuja una pose como figura de trazos gruesos. Las coordenadas normalizadas se escalan
 * al tamaño del lienzo, que debe tener la misma proporción que el video de origen.
 * [mirrored] la refleja horizontalmente (como en un espejo).
 */
@Composable
fun PoseFigure(
    frame: PoseFrame,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp,
    mirrored: Boolean = false,
) {
    Canvas(modifier = modifier) {
        drawPose(frame, color, strokeWidth.toPx(), mirrored)
    }
}

fun DrawScope.drawPose(frame: PoseFrame, color: Color, stroke: Float, mirrored: Boolean) {
    fun point(landmark: PoseLandmark): Offset {
        val l = frame[landmark]
        val x = if (mirrored) 1f - l.x else l.x
        return Offset(x * size.width, l.y * size.height)
    }
    for (bone in Skeleton.bones) {
        drawLine(color, point(bone.from), point(bone.to), strokeWidth = stroke, cap = StrokeCap.Round)
    }
    // Cabeza: círculo centrado entre las orejas, con radio proporcional a su separación.
    val leftEar = point(PoseLandmark.LEFT_EAR)
    val rightEar = point(PoseLandmark.RIGHT_EAR)
    val nose = point(PoseLandmark.NOSE)
    val center = Offset((leftEar.x + rightEar.x) / 2f, nose.y - stroke * 0.3f)
    val radius = (hypot(leftEar.x - rightEar.x, leftEar.y - rightEar.y) / 2f).coerceAtLeast(stroke * 1.6f) * 1.08f
    drawCircle(color, radius = radius, center = center)
}
