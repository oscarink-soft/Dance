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
import com.disisot.app.domain.floor.FloorPerspective
import com.disisot.app.domain.model.Bone
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.model.Skeleton
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.GhostPlacement
import com.disisot.app.domain.practice.ViewportMapper
import com.disisot.app.domain.scoring.Match
import com.disisot.app.domain.scoring.SegmentMatches
import com.disisot.app.ui.components.drawFloorGridFront
import com.disisot.app.ui.theme.DanceTheme
import kotlin.math.hypot

/**
 * Esqueleto del usuario sobre la cámara. [pose] y [feedback] se leen al dibujar, así que un
 * cuadro nuevo solo vuelve a pintar el lienzo, sin recomponer la pantalla.
 *
 * Mientras se baila, cada segmento toma el color de su parecido con el instructor (verde,
 * amarillo, rosa); lo que no se compara queda blanco. Los segmentos en rosa además se dibujan
 * más gruesos, para distinguirlos aunque no se perciban bien los colores.
 */
@Composable
fun SkeletonOverlay(
    pose: () -> DetectedPose?,
    color: Color,
    outline: Color,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
    feedback: () -> SegmentMatches? = { null },
) {
    val colors = DanceTheme.colors
    val good = colors.feedbackGood
    val close = colors.feedbackClose
    val off = colors.feedbackOff
    Canvas(modifier) {
        val current = pose() ?: return@Canvas
        val matches = feedback()
        if (matches == null) {
            drawDetectedPose(current, color, outline, mirrored)
        } else {
            drawDetectedPose(
                pose = current,
                color = NEUTRAL,
                outline = outline,
                mirrored = mirrored,
                boneColor = { bone ->
                    when (matches.forBone(bone)) {
                        Match.GOOD -> good
                        Match.CLOSE -> close
                        Match.OFF -> off
                        Match.UNKNOWN -> NEUTRAL
                    }
                },
                boneWidth = { bone -> if (matches.forBone(bone) == Match.OFF) OFF_WIDTH else 1f },
            )
        }
    }
}

/** Segmentos sin comparar y cabeza mientras hay colores de comparación. */
private val NEUTRAL = Color(0xE6FFFFFF)
private const val OFF_WIDTH = 1.35f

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

/**
 * La cuadrícula del piso bajo la silueta del instructor, en perspectiva y con la misma escala y
 * posición ([placement]): los pies de la silueta pisan sus cuadros. Así se ve si el paso va hacia
 * adelante, hacia atrás o a un lado. Líneas blancas finas con una sombra oscura, para leerlas
 * sobre un piso claro u oscuro.
 */
@Composable
fun FloorGridOverlay(
    floor: FloorPerspective,
    placement: () -> GhostPlacement?,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val current = placement() ?: return@Canvas
        val mapper = ViewportMapper(current.imageWidth, current.imageHeight, size.width, size.height, mirrored)
        val w = current.imageWidth.toFloat()
        val h = current.imageHeight.toFloat()
        val toView = { x: Float, y: Float ->
            val p = mapper.toView(current.imageX(x) / w, current.imageY(y) / h)
            Offset(p.x, p.y)
        }
        drawFloorGridFront(floor, GRID_SHADOW, 3.dp.toPx(), toView)
        drawFloorGridFront(floor, GRID_LINE, 1.5.dp.toPx(), toView)
    }
}

private val GRID_LINE = Color.White.copy(alpha = 0.55f)
private val GRID_SHADOW = Color.Black.copy(alpha = 0.22f)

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
    boneColor: ((Bone) -> Color)? = null,
    boneWidth: ((Bone) -> Float)? = null,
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
    fun width(bone: Bone) = stroke * (boneWidth?.invoke(bone) ?: 1f)
    if (outline != null) {
        for (bone in bones) {
            drawLine(outline, point(bone.from), point(bone.to), strokeWidth = width(bone) + outlineStroke - stroke, cap = StrokeCap.Round)
        }
    }
    for (bone in bones) {
        drawLine(boneColor?.invoke(bone) ?: color, point(bone.from), point(bone.to), strokeWidth = width(bone), cap = StrokeCap.Round)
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
