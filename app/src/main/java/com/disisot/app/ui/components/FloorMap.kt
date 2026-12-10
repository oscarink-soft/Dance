package com.disisot.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disisot.app.R
import com.disisot.app.domain.floor.FloorMark
import com.disisot.app.domain.floor.FloorPoint
import com.disisot.app.domain.floor.FloorGrid
import com.disisot.app.domain.floor.Foot
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.floor.FootworkState
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.MangoPalette
import kotlin.math.min

/** Colores de la vista superior: cada pie con su color, su letra y sus números. */
@Immutable
data class FloorMapColors(
    val left: Color,
    val onLeft: Color,
    val leftText: Color,
    val right: Color,
    val onRight: Color,
    val rightText: Color,
    /** Línea de la pantalla y su etiqueta. */
    val guide: Color,
    /** Líneas de la cuadrícula del piso. */
    val grid: Color,
) {
    fun fill(foot: Foot) = if (foot == Foot.LEFT) left else right
    fun on(foot: Foot) = if (foot == Foot.LEFT) onLeft else onRight
    fun text(foot: Foot) = if (foot == Foot.LEFT) leftText else rightText
}

object FloorMapDefaults {
    /** Sobre el fondo de la app (detalle de la lección), en tema claro u oscuro. */
    @Composable
    fun onSurface(): FloorMapColors {
        val scheme = MaterialTheme.colorScheme
        val colors = DanceTheme.colors
        return FloorMapColors(
            left = scheme.primary,
            onLeft = scheme.onPrimary,
            leftText = colors.brandText,
            right = scheme.onBackground,
            onRight = scheme.background,
            rightText = scheme.onBackground,
            guide = colors.muted,
            grid = scheme.onBackground.copy(alpha = 0.16f),
        )
    }

    /** Sobre la cámara, dentro de un recuadro oscuro. */
    fun onCamera(): FloorMapColors = FloorMapColors(
        left = MangoPalette.MangoDark,
        onLeft = MangoPalette.OnMangoDark,
        leftText = MangoPalette.MangoTextDark,
        right = Color(0xFFF4F0E9),
        onRight = Color(0xFF1F1A16),
        rightText = Color(0xFFF4F0E9),
        guide = Color.White.copy(alpha = 0.6f),
        grid = Color.White.copy(alpha = 0.2f),
    )
}

/**
 * Los pasos vistos desde arriba, como en los diagramas de una academia. Arriba está la pantalla:
 * quien baila mira hacia allá, así que su pie izquierdo queda a la izquierda.
 *
 * - Cada lugar donde cae un pie lleva un contorno punteado con sus números ("3·6"). El del
 *   siguiente paso se resalta.
 * - Los pies se dibujan donde están en [beat] (ver [Footwork.stateAt]): relleno el que lleva el
 *   peso, solo contorno el que está libre. El que viaja se desliza hasta su lugar.
 * - Debajo, la cuadrícula del piso ([FloorGrid]): cuadros de tamaño real que cubren justo la zona
 *   por la que se mueven los pies.
 *
 * [beat] se lee al dibujar: en la práctica cambia en cada cuadro sin recomponer.
 */
@Composable
fun FloorMap(
    footwork: Footwork,
    beat: () -> Double,
    colors: FloorMapColors,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val grid = remember(footwork) { FloorGrid.of(footwork) }
    val locale = LocalConfiguration.current.locales[0]
    val screenLabel = stringResource(R.string.floor_screen).uppercase(locale)
    val letters = stringResource(R.string.floor_letter_left) to stringResource(R.string.floor_letter_right)
    val labelStyle = remember(large) { TextStyle(fontSize = if (large) 16.sp else 12.sp, fontWeight = FontWeight.Bold) }
    val guideStyle = remember(large) {
        TextStyle(fontSize = if (large) 12.sp else 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
    }
    Canvas(modifier) {
        val state = footwork.stateAt(beat())
        val area = drawScreenGuide(screenLabel, measurer, guideStyle, colors.guide, large)
        val layout = FloorLayout.fit(footwork, grid, area, measurer, labelStyle, gap = (if (large) 6.dp else 4.dp).toPx())
        drawGrid(grid, layout, colors.grid)
        val upcoming = footwork.marks.firstOrNull { it.foot == state.upcoming.foot && state.upcoming.count in it.counts }
        for (mark in footwork.marks) {
            // Bajo un pie ya puesto, el contorno punteado solo ensuciaría su borde.
            if (state.feet[mark.foot].distanceTo(mark.at) < COVERED_CM) continue
            drawMark(mark, layout, colors, highlighted = mark === upcoming)
        }
        for (mark in footwork.marks) {
            drawMarkLabel(mark, layout, measurer, labelStyle, colors, emphasized = if (mark === upcoming) state.upcoming.count else null)
        }
        drawFeet(state, layout, colors, measurer, letters)
    }
}

/** Dibuja la línea de la pantalla con su etiqueta arriba y devuelve el área que queda para el piso. */
private fun DrawScope.drawScreenGuide(label: String, measurer: TextMeasurer, style: TextStyle, color: Color, large: Boolean): Rect {
    val padding = (if (large) 14.dp else 8.dp).toPx()
    val lineY = padding + 1.5.dp.toPx()
    val lineHalf = size.width * 0.2f
    drawLine(
        color = color,
        start = Offset(size.width / 2 - lineHalf, lineY),
        end = Offset(size.width / 2 + lineHalf, lineY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
    )
    val text = measurer.measure(label, style.copy(color = color))
    val textTop = lineY + 4.dp.toPx()
    drawText(text, topLeft = Offset((size.width - text.size.width) / 2, textTop))
    val top = textTop + text.size.height + (if (large) 10.dp else 6.dp).toPx()
    return Rect(padding, top, size.width - padding, size.height - padding)
}

/** Escala y posición del piso dentro del área, y dónde va el número de cada huella. */
private class FloorLayout(
    private val centerX: Float,
    private val centerY: Float,
    /** Píxeles por centímetro. */
    val scale: Float,
    val labels: Map<FloorMark, Offset>,
) {
    fun toScreen(point: FloorPoint): Offset = Offset(centerX + point.x * scale, centerY - point.y * scale)

    fun footRect(at: FloorPoint): Rect {
        val center = toScreen(at)
        return Rect(
            center.x - FOOT_HALF_WIDTH * scale,
            center.y - FOOT_HALF_LENGTH * scale,
            center.x + FOOT_HALF_WIDTH * scale,
            center.y + FOOT_HALF_LENGTH * scale,
        )
    }

    companion object {
        fun fit(footwork: Footwork, grid: FloorGrid, area: Rect, measurer: TextMeasurer, style: TextStyle, gap: Float): FloorLayout {
            val bounds = footwork.bounds
            val labelSizes = footwork.marks.associateWith { measurer.measure(countsText(it.counts, null, Color.Unspecified, Color.Unspecified), style).size }
            val labelWidth = (labelSizes.values.maxOfOrNull { it.width } ?: 0).toFloat()
            val labelHeight = (labelSizes.values.maxOfOrNull { it.height } ?: 0).toFloat()
            // Todo el piso a la vista: los pies y la cuadrícula.
            val minX = minOf(bounds.minX - FOOT_HALF_WIDTH, grid.minX)
            val maxX = maxOf(bounds.maxX + FOOT_HALF_WIDTH, grid.maxX)
            val minY = minOf(bounds.minY - FOOT_HALF_LENGTH, grid.minY)
            val maxY = maxOf(bounds.maxY + FOOT_HALF_LENGTH, grid.maxY)
            val spanX = maxX - minX
            val spanY = maxY - minY
            // Los números van sobre todo a los costados: a lo alto solo se deja medio número por lado.
            val roomX = area.width - 2 * (labelWidth + gap)
            val roomY = area.height - labelHeight
            // Tope: una huella no ocupa más de la mitad del alto, aunque el paso sea corto.
            val scale = minOf(roomX / spanX, roomY / spanY, area.height * 0.5f / (2 * FOOT_HALF_LENGTH)).coerceAtLeast(0.1f)
            val centerX = area.center.x - (minX + maxX) / 2 * scale
            val centerY = area.center.y + (minY + maxY) / 2 * scale
            val draft = FloorLayout(centerX, centerY, scale, emptyMap())
            return FloorLayout(centerX, centerY, scale, placeLabels(footwork.marks, draft, labelSizes, area, gap))
        }

        /**
         * Pone cada número al costado exterior de su huella; si choca con otra huella o con
         * otro número, prueba debajo, arriba y al costado interior.
         */
        private fun placeLabels(
            marks: List<FloorMark>,
            layout: FloorLayout,
            sizes: Map<FloorMark, androidx.compose.ui.unit.IntSize>,
            area: Rect,
            gap: Float,
        ): Map<FloorMark, Offset> {
            val feet = marks.map { layout.footRect(it.at) }
            val taken = mutableListOf<Rect>()
            val placed = mutableMapOf<FloorMark, Offset>()
            for (mark in marks) {
                val size = sizes.getValue(mark)
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val foot = layout.footRect(mark.at)
                val outerLeft = Offset(foot.left - gap - w, foot.center.y - h / 2)
                val outerRight = Offset(foot.right + gap, foot.center.y - h / 2)
                val below = Offset(foot.center.x - w / 2, foot.bottom + gap)
                val above = Offset(foot.center.x - w / 2, foot.top - gap - h)
                val candidates = if (mark.foot == Foot.LEFT) {
                    listOf(outerLeft, below, above, outerRight)
                } else {
                    listOf(outerRight, below, above, outerLeft)
                }
                val fits = { offset: Offset ->
                    val rect = Rect(offset, Size(w, h))
                    rect.left >= area.left - gap && rect.right <= area.right + gap &&
                        rect.top >= area.top - gap && rect.bottom <= area.bottom + gap &&
                        feet.none { it.overlaps(rect) } && taken.none { it.overlaps(rect) }
                }
                val chosen = candidates.firstOrNull(fits) ?: candidates.first()
                taken += Rect(chosen, Size(w, h))
                placed[mark] = chosen
            }
            return placed
        }
    }
}

/** "3·6", con el tiempo [emphasized] en color pleno y los demás atenuados. */
private fun countsText(counts: List<Int>, emphasized: Int?, strong: Color, dim: Color): AnnotatedString = buildAnnotatedString {
    counts.forEachIndexed { index, count ->
        if (index > 0) withStyle(SpanStyle(color = dim)) { append("·") }
        val color = if (emphasized == null || count == emphasized) strong else dim
        withStyle(SpanStyle(color = color)) { append(count.toString()) }
    }
}

/** La cuadrícula del piso: líneas finas, todas iguales, debajo de todo lo demás. */
private fun DrawScope.drawGrid(grid: FloorGrid, layout: FloorLayout, color: Color) {
    val stroke = 1.dp.toPx()
    for (x in grid.xLines) {
        drawLine(color, layout.toScreen(FloorPoint(x, grid.minY)), layout.toScreen(FloorPoint(x, grid.maxY)), strokeWidth = stroke)
    }
    for (y in grid.yLines) {
        drawLine(color, layout.toScreen(FloorPoint(grid.minX, y)), layout.toScreen(FloorPoint(grid.maxX, y)), strokeWidth = stroke)
    }
}

private fun DrawScope.drawMark(mark: FloorMark, layout: FloorLayout, colors: FloorMapColors, highlighted: Boolean) {
    val color = colors.fill(mark.foot).copy(alpha = if (highlighted) 1f else MARK_ALPHA)
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
    drawPath(
        path = solePath(mark.foot, mark.at, layout),
        color = color,
        style = Stroke(width = (if (highlighted) 2.dp else 1.5.dp).toPx(), pathEffect = dash),
    )
}

private fun DrawScope.drawMarkLabel(
    mark: FloorMark,
    layout: FloorLayout,
    measurer: TextMeasurer,
    style: TextStyle,
    colors: FloorMapColors,
    emphasized: Int?,
) {
    val strong = colors.text(mark.foot)
    val dim = strong.copy(alpha = MARK_ALPHA)
    val text = countsText(mark.counts, emphasized, strong = if (emphasized != null) strong else dim, dim = dim)
    val topLeft = layout.labels[mark] ?: return
    drawText(measurer.measure(text, style), topLeft = topLeft)
}

private fun DrawScope.drawFeet(
    state: FootworkState,
    layout: FloorLayout,
    colors: FloorMapColors,
    measurer: TextMeasurer,
    letters: Pair<String, String>,
) {
    // El pie libre primero: si se cruzan, el que lleva el peso queda encima.
    val order = if (state.weight == Foot.LEFT) listOf(Foot.RIGHT, Foot.LEFT) else listOf(Foot.LEFT, Foot.RIGHT)
    for (foot in order) {
        val at = state.feet[foot]
        val path = solePath(foot, at, layout)
        val color = colors.fill(foot)
        val loaded = foot == state.weight
        if (loaded) {
            drawPath(path, color, style = Fill)
        } else {
            drawPath(path, color.copy(alpha = 0.22f), style = Fill)
            drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
        }
        drawFootLetter(
            letter = if (foot == Foot.LEFT) letters.first else letters.second,
            center = layout.toScreen(at),
            soleWidth = 2 * FOOT_HALF_WIDTH * layout.scale,
            color = if (loaded) colors.on(foot) else color,
            measurer = measurer,
        )
    }
}

/** La letra del pie (I / D), solo si la huella es lo bastante ancha para leerla. */
private fun DrawScope.drawFootLetter(letter: String, center: Offset, soleWidth: Float, color: Color, measurer: TextMeasurer) {
    if (soleWidth < 11.dp.toPx()) return
    val fontSize = min(soleWidth * 0.75f, 18.dp.toPx()).toSp()
    val text: TextLayoutResult = measurer.measure(letter, TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold, color = color))
    drawText(text, topLeft = Offset(center.x - text.size.width / 2, center.y - text.size.height / 2))
}

/**
 * Suela de un pie, de 26 × 10 cm, con la punta hacia la pantalla. El dedo gordo va del lado de
 * adentro: a la derecha de la huella izquierda y a la izquierda de la derecha.
 */
private fun solePath(foot: Foot, at: FloorPoint, layout: FloorLayout): Path {
    // Contorno en cm desde el talón: y hacia la punta, x positivo hacia el dedo gordo (hacia el otro pie).
    val inner = if (foot == Foot.RIGHT) 1f else -1f
    fun p(x: Float, y: Float): Offset = layout.toScreen(FloorPoint(at.x - inner * x, at.y + y))
    return Path().apply {
        val start = p(0f, -13f)
        moveTo(start.x, start.y)
        cubic(p(-3.4f, -13f), p(-3.6f, -6f), p(-3.9f, -1f))
        cubic(p(-4.3f, 4f), p(-5f, 8f), p(-4.2f, 10.8f))
        cubic(p(-3.2f, 13.6f), p(2.4f, 14.2f), p(4.1f, 11.6f))
        cubic(p(5.2f, 9.8f), p(4.9f, 5.5f), p(4.2f, 1.5f))
        cubic(p(3.4f, -3f), p(3.6f, -9f), p(3.1f, -11.2f))
        cubic(p(2.6f, -13f), p(1.2f, -13f), start)
        close()
    }
}

private fun Path.cubic(c1: Offset, c2: Offset, end: Offset) = cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)

private const val FOOT_HALF_LENGTH = FloorGrid.FOOT_HALF_LENGTH_CM
private const val FOOT_HALF_WIDTH = FloorGrid.FOOT_HALF_WIDTH_CM
private const val MARK_ALPHA = 0.45f
private const val COVERED_CM = 0.5f
