package com.disisot.app.domain.floor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloorGridTest {

    private val start = FeetPosition(left = FloorPoint(-8f, 0f), right = FloorPoint(8f, 0f))

    private fun footwork(vararg steps: FloorStep, from: FeetPosition = start) =
        Footwork(FloorPlan(start = from, steps = steps.toList(), countsPerCycle = 8))

    private val forwardBack = footwork(
        FloorStep(1, Foot.LEFT, FloorPoint(-8f, 16f)),
        FloorStep(3, Foot.LEFT, FloorPoint(-8f, 0f)),
        FloorStep(5, Foot.RIGHT, FloorPoint(8f, -16f)),
        FloorStep(7, Foot.RIGHT, FloorPoint(8f, 0f)),
    )

    private val lateral = footwork(
        FloorStep(1, Foot.LEFT, FloorPoint(-21f, 0f)),
        FloorStep(3, Foot.LEFT, FloorPoint(-8f, 0f)),
        FloorStep(5, Foot.RIGHT, FloorPoint(21f, 0f)),
        FloorStep(7, Foot.RIGHT, FloorPoint(8f, 0f)),
    )

    /** Ninguna huella (centro ± medio pie) se sale de la cuadrícula. */
    private fun assertCoversFeet(grid: FloorGrid, footwork: Footwork) {
        val b = footwork.bounds
        assertTrue(grid.minX <= b.minX - FloorGrid.FOOT_HALF_WIDTH_CM)
        assertTrue(grid.maxX >= b.maxX + FloorGrid.FOOT_HALF_WIDTH_CM)
        assertTrue(grid.minY <= b.minY - FloorGrid.FOOT_HALF_LENGTH_CM)
        assertTrue(grid.maxY >= b.maxY + FloorGrid.FOOT_HALF_LENGTH_CM)
    }

    @Test
    fun `el basico adelante y atras usa pocos cuadros de 20 cm`() {
        val grid = FloorGrid.of(forwardBack)
        assertEquals(20f, grid.cellCm)
        assertEquals(listOf(-20f, 0f, 20f), grid.xLines)
        assertEquals(listOf(-30f, -10f, 10f, 30f), grid.yLines)
        assertEquals(2, grid.columns)
        assertEquals(3, grid.rows)
        assertCoversFeet(grid, forwardBack)
    }

    @Test
    fun `un paso que recorre mas piso usa mas cuadros`() {
        val grid = FloorGrid.of(lateral)
        assertEquals(20f, grid.cellCm)
        assertEquals(listOf(-40f, -20f, 0f, 20f, 40f), grid.xLines)
        assertEquals(3, grid.rows)
        assertTrue(grid.columns > FloorGrid.of(forwardBack).columns)
        assertCoversFeet(grid, lateral)
    }

    @Test
    fun `una linea pasa entre los pies y la salida queda al centro de una fila`() {
        val grid = FloorGrid.of(forwardBack)
        assertTrue(0f in grid.xLines)
        // El paso adelante (16 cm) cae en la fila siguiente; el de atrás, en la anterior.
        val row = { y: Float -> grid.yLines.indexOfLast { it <= y } }
        assertEquals(row(0f) + 1, row(16f))
        assertEquals(row(0f) - 1, row(-16f))
        assertEquals(0f, (grid.yLines[row(0f)] + grid.yLines[row(0f) + 1]) / 2f, 0.001f)
    }

    @Test
    fun `la fila de salida sigue a los pies aunque no arranquen en y = 0`() {
        val shifted = FeetPosition(left = FloorPoint(-8f, 30f), right = FloorPoint(8f, 30f))
        val steps = footwork(FloorStep(1, Foot.LEFT, FloorPoint(-8f, 50f)), FloorStep(3, Foot.LEFT, FloorPoint(-8f, 30f)), from = shifted)
        val grid = FloorGrid.of(steps)
        // Los pies de salida (y = 30) quedan en la fila 20–40.
        assertTrue(20f in grid.yLines && 40f in grid.yLines)
        assertCoversFeet(grid, steps)
    }

    @Test
    fun `si el movimiento es muy grande los cuadros crecen para no pasar de 8 por lado`() {
        val wide = footwork(
            FloorStep(1, Foot.LEFT, FloorPoint(-120f, 60f)),
            FloorStep(3, Foot.LEFT, FloorPoint(-8f, 0f)),
            FloorStep(5, Foot.RIGHT, FloorPoint(120f, -60f)),
            FloorStep(7, Foot.RIGHT, FloorPoint(8f, 0f)),
        )
        val grid = FloorGrid.of(wide)
        assertEquals(40f, grid.cellCm)
        assertTrue(grid.columns <= FloorGrid.MAX_CELLS && grid.rows <= FloorGrid.MAX_CELLS)
        assertCoversFeet(grid, wide)
    }
}
