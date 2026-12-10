package com.disisot.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.disisot.app.domain.floor.FloorPerspective

/**
 * La cuadrícula del piso vista de frente, en perspectiva, bajo los pies del instructor. Sirve
 * para leer la profundidad: un pie que va hacia adelante cruza las líneas a lo ancho hacia abajo.
 *
 * [toView] lleva un píxel del video del instructor a la pantalla (con el mismo recorte, escala y
 * espejo que la figura que se dibuja encima).
 */
fun DrawScope.drawFloorGridFront(
    floor: FloorPerspective,
    color: Color,
    strokeWidth: Float,
    toView: (videoX: Float, videoY: Float) -> Offset,
) {
    val grid = floor.grid
    val projection = floor.projection
    val point = FloatArray(2)
    fun at(x: Float, y: Float): Offset {
        projection.project(x, y, point)
        return toView(point[0], point[1])
    }
    for (x in grid.xLines) {
        drawLine(color, at(x, grid.minY), at(x, grid.maxY), strokeWidth = strokeWidth)
    }
    for (y in grid.yLines) {
        drawLine(color, at(grid.minX, y), at(grid.maxX, y), strokeWidth = strokeWidth)
    }
}
