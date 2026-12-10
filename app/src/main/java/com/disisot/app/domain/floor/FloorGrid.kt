package com.disisot.app.domain.floor

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Cuadrícula del piso que se dibuja bajo los pies: cuadros de [cellCm] que cubren justo la zona
 * por la que se mueven. Un básico en su lugar queda en pocos cuadros; un paso que recorre más
 * piso, en más cuadros. Así el tamaño de la cuadrícula dice cuánto se mueve la lección.
 *
 * - Una línea a lo largo pasa entre los dos pies (x = 0): cada pie arranca en su columna.
 * - Las líneas a lo ancho van a medio cuadro de la posición inicial: los pies arrancan en el
 *   centro de una fila, y un paso adelante o atrás cae en la fila siguiente.
 *
 * Las posiciones son las de [FloorPoint]: centímetros, x a la derecha de la persona, y hacia adelante.
 */
data class FloorGrid(
    val cellCm: Float,
    /** Líneas a lo largo (x constante), de izquierda a derecha. */
    val xLines: List<Float>,
    /** Líneas a lo ancho (y constante), de atrás hacia adelante. */
    val yLines: List<Float>,
) {
    val minX: Float get() = xLines.first()
    val maxX: Float get() = xLines.last()
    val minY: Float get() = yLines.first()
    val maxY: Float get() = yLines.last()
    val columns: Int get() = xLines.size - 1
    val rows: Int get() = yLines.size - 1

    companion object {
        /** Largo y ancho de una huella (los mismos que dibuja la vista superior). */
        const val FOOT_HALF_LENGTH_CM = 13f
        const val FOOT_HALF_WIDTH_CM = 5f

        /** Tamaños de cuadro posibles: el más chico con el que la cuadrícula no pase de [MAX_CELLS] por lado. */
        val CELL_SIZES_CM = listOf(20f, 40f, 80f, 160f)
        const val MAX_CELLS = 8

        fun of(footwork: Footwork): FloorGrid {
            val bounds = footwork.bounds
            val minX = bounds.minX - FOOT_HALF_WIDTH_CM
            val maxX = bounds.maxX + FOOT_HALF_WIDTH_CM
            // Fila de salida centrada en la posición inicial de los pies.
            val start = footwork.plan.start
            val rowCenter = (start.left.y + start.right.y) / 2f
            val minY = bounds.minY - FOOT_HALF_LENGTH_CM
            val maxY = bounds.maxY + FOOT_HALF_LENGTH_CM
            var grid = build(CELL_SIZES_CM.first(), minX, maxX, minY, maxY, rowCenter)
            for (cell in CELL_SIZES_CM.drop(1)) {
                if (maxOf(grid.columns, grid.rows) <= MAX_CELLS) break
                grid = build(cell, minX, maxX, minY, maxY, rowCenter)
            }
            return grid
        }

        private fun build(cell: Float, minX: Float, maxX: Float, minY: Float, maxY: Float, rowCenter: Float): FloorGrid {
            // Ningún pie queda fuera de la cuadrícula.
            val first = floor(minX / cell).toInt()
            val last = ceil(maxX / cell).toInt().coerceAtLeast(first + 1)
            val offset = rowCenter - cell / 2f
            val firstRow = floor((minY - offset) / cell).toInt()
            val lastRow = ceil((maxY - offset) / cell).toInt().coerceAtLeast(firstRow + 1)
            return FloorGrid(
                cellCm = cell,
                xLines = (first..last).map { it * cell },
                yLines = (firstRow..lastRow).map { offset + it * cell },
            )
        }
    }
}
