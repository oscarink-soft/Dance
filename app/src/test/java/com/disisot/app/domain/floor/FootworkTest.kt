package com.disisot.app.domain.floor

import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.practice.SessionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FootworkTest {

    /** Básico adelante y atrás: izquierdo adelante en el 1, derecho atrás en el 5. */
    private val forwardBack = Footwork(
        FloorPlan(
            start = FeetPosition(left = FloorPoint(-8f, 0f), right = FloorPoint(8f, 0f)),
            steps = listOf(
                FloorStep(1, Foot.LEFT, FloorPoint(-8f, 16f)),
                FloorStep(2, Foot.RIGHT, null),
                FloorStep(3, Foot.LEFT, FloorPoint(-8f, 0f)),
                FloorStep(5, Foot.RIGHT, FloorPoint(8f, -16f)),
                FloorStep(6, Foot.LEFT, null),
                FloorStep(7, Foot.RIGHT, FloorPoint(8f, 0f)),
            ),
            countsPerCycle = 8,
        ),
    )

    /** Básico lateral: izquierdo hacia su izquierda en el 1, derecho hacia su derecha en el 5. */
    private val lateral = Footwork(
        FloorPlan(
            start = FeetPosition(left = FloorPoint(-8f, 0f), right = FloorPoint(8f, 0f)),
            steps = listOf(
                FloorStep(1, Foot.LEFT, FloorPoint(-21f, 0f)),
                FloorStep(2, Foot.RIGHT, null),
                FloorStep(3, Foot.LEFT, FloorPoint(-8f, 0f)),
                FloorStep(5, Foot.RIGHT, FloorPoint(21f, 0f)),
                FloorStep(6, Foot.LEFT, null),
                FloorStep(7, Foot.RIGHT, FloorPoint(8f, 0f)),
            ),
            countsPerCycle = 8,
        ),
    )

    private fun assertPoint(expectedX: Float, expectedY: Float, actual: FloorPoint) {
        assertEquals("x", expectedX, actual.x, 0.01f)
        assertEquals("y", expectedY, actual.y, 0.01f)
    }

    @Test
    fun `al caer el 1 el izquierdo esta adelante y lleva el peso`() {
        val state = forwardBack.stateAt(0.0)

        assertEquals(1, state.count)
        assertPoint(-8f, 16f, state.feet.left)
        assertPoint(8f, 0f, state.feet.right)
        assertEquals(Foot.LEFT, state.weight)
        // En el 2 el derecho solo recibe el peso: ningún pie viaja durante el 1.
        assertNull(state.moving)
        assertEquals(2, state.upcoming.count)
        assertPoint(8f, 0f, state.upcomingAt)
    }

    @Test
    fun `el pie viaja durante el tiempo anterior al suyo`() {
        // A mitad del 2, el izquierdo va de regreso para caer en el 3.
        val state = forwardBack.stateAt(1.5)

        assertEquals(2, state.count)
        assertEquals(Foot.LEFT, state.moving)
        assertPoint(-8f, 8f, state.feet.left)
        assertEquals(Foot.RIGHT, state.weight)
        assertEquals(3, state.upcoming.count)
        assertPoint(-8f, 0f, state.upcomingAt)
    }

    @Test
    fun `el movimiento se suaviza al salir y al llegar`() {
        val early = forwardBack.stateAt(1.25).feet.left.y
        val late = forwardBack.stateAt(1.75).feet.left.y

        // Un cuarto de tiempo recorre menos de un cuarto del camino (16 cm): arranca suave.
        assertEquals(16f - 16f * 0.15625f, early, 0.01f)
        assertEquals(16f * 0.15625f, late, 0.01f)
    }

    @Test
    fun `en la pausa del 4 el derecho ya se prepara para ir atras en el 5`() {
        val start = forwardBack.stateAt(3.0)
        assertEquals(4, start.count)
        assertPoint(-8f, 0f, start.feet.left)
        assertPoint(8f, 0f, start.feet.right)
        assertEquals(Foot.LEFT, start.weight)

        val middle = forwardBack.stateAt(3.5)
        assertEquals(Foot.RIGHT, middle.moving)
        assertPoint(8f, -8f, middle.feet.right)
        assertEquals(5, middle.upcoming.count)
        assertPoint(8f, -16f, middle.upcomingAt)
    }

    @Test
    fun `del 8 al 1 da la vuelta y acepta tiempos negativos`() {
        val state = forwardBack.stateAt(7.5)
        assertEquals(8, state.count)
        assertEquals(Foot.LEFT, state.moving)
        assertPoint(-8f, 8f, state.feet.left)
        assertEquals(Foot.RIGHT, state.weight)
        assertEquals(1, state.upcoming.count)

        assertEquals(state, forwardBack.stateAt(-0.5))
        assertEquals(state, forwardBack.stateAt(15.5))
    }

    @Test
    fun `antes del primer paso del ciclo el peso viene de la vuelta anterior`() {
        val footwork = Footwork(
            FloorPlan(
                start = FeetPosition(FloorPoint(-8f, 0f), FloorPoint(8f, 0f)),
                steps = listOf(FloorStep(2, Foot.LEFT, null), FloorStep(6, Foot.RIGHT, null)),
                countsPerCycle = 8,
            ),
        )

        assertEquals(Foot.RIGHT, footwork.stateAt(0.0).weight)
        assertEquals(Foot.LEFT, footwork.stateAt(1.0).weight)
        assertEquals(2, footwork.stateAt(0.0).upcoming.count)
        assertEquals(6, footwork.stateAt(2.0).upcoming.count)
    }

    @Test
    fun `las huellas agrupan los tiempos que caen en el mismo lugar`() {
        val marks = forwardBack.marks.associate { (it.foot to it.at) to it.counts }

        assertEquals(4, marks.size)
        assertEquals(listOf(1), marks[Foot.LEFT to FloorPoint(-8f, 16f)])
        assertEquals(listOf(3, 6), marks[Foot.LEFT to FloorPoint(-8f, 0f)])
        assertEquals(listOf(2, 7), marks[Foot.RIGHT to FloorPoint(8f, 0f)])
        assertEquals(listOf(5), marks[Foot.RIGHT to FloorPoint(8f, -16f)])
    }

    @Test
    fun `los limites cubren todas las posiciones`() {
        assertEquals(FloorBounds(minX = -8f, maxX = 8f, minY = -16f, maxY = 16f), forwardBack.bounds)
        assertEquals(FloorBounds(minX = -21f, maxX = 21f, minY = 0f, maxY = 0f), lateral.bounds)
    }

    @Test
    fun `cada paso se describe con su direccion`() {
        assertEquals(
            listOf(
                StepSummary(1, Foot.LEFT, StepKind.MOVE, forward = 1, side = 0),
                StepSummary(2, Foot.RIGHT, StepKind.WEIGHT, forward = 0, side = 0),
                StepSummary(3, Foot.LEFT, StepKind.HOME, forward = 0, side = 0),
                StepSummary(5, Foot.RIGHT, StepKind.MOVE, forward = -1, side = 0),
                StepSummary(6, Foot.LEFT, StepKind.WEIGHT, forward = 0, side = 0),
                StepSummary(7, Foot.RIGHT, StepKind.HOME, forward = 0, side = 0),
            ),
            forwardBack.summaries,
        )
        assertEquals(StepSummary(1, Foot.LEFT, StepKind.MOVE, forward = 0, side = -1), lateral.summaries[0])
        assertEquals(StepSummary(5, Foot.RIGHT, StepKind.MOVE, forward = 0, side = 1), lateral.summaries[3])
    }

    private fun snapshot(phase: SessionPhase, elapsedMs: Long, resumeElapsedMs: Long = 0L) = SessionSnapshot(
        phase = phase,
        elapsedMs = elapsedMs,
        lessonTimeMs = 0L,
        count = null,
        lap = 0,
        interrupted = false,
        speed = 1f,
        loop = false,
        resumeElapsedMs = resumeElapsedMs,
    )

    @Test
    fun `en la practica sigue el reloj solo mientras se baila`() {
        val bpm = 120 // 500 ms por tiempo

        assertEquals(2.5, snapshot(SessionPhase.DANCING, elapsedMs = 1_250).footworkBeat(bpm), 1e-9)
        // Esperando o en pausa: posición de salida, con el paso del 1 como siguiente.
        val waiting = snapshot(SessionPhase.WAITING, elapsedMs = 0).footworkBeat(bpm)
        assertEquals(-1.0, waiting, 1e-9)
        assertEquals(1, forwardBack.stateAt(waiting).upcoming.count)
        assertPoint(-8f, 0f, forwardBack.stateAt(waiting).feet.left)
        assertEquals(7.0, snapshot(SessionPhase.PAUSED, elapsedMs = 4_000, resumeElapsedMs = 4_000).footworkBeat(bpm), 1e-9)
        assertEquals(-1.0, snapshot(SessionPhase.FINISHED, elapsedMs = 16_000).footworkBeat(bpm), 1e-9)
    }

    @Test
    fun `en la entrada espera quieto y en el 8 empieza a viajar hacia el 1`() {
        val bpm = 120
        // 5, 6, 7: quieto en la posición de salida.
        assertEquals(-1.0, snapshot(SessionPhase.COUNT_IN, elapsedMs = -2_000).footworkBeat(bpm), 1e-9)
        assertEquals(-1.0, snapshot(SessionPhase.COUNT_IN, elapsedMs = -600).footworkBeat(bpm), 1e-9)
        // 8: el izquierdo ya va hacia adelante.
        val eight = snapshot(SessionPhase.COUNT_IN, elapsedMs = -250).footworkBeat(bpm)
        assertEquals(-0.5, eight, 1e-9)
        assertEquals(Foot.LEFT, forwardBack.stateAt(eight).moving)
        // Al retomar en el segundo compás pasa lo mismo, un compás después.
        assertEquals(7.0, snapshot(SessionPhase.COUNT_IN, elapsedMs = 2_000, resumeElapsedMs = 4_000).footworkBeat(bpm), 1e-9)
    }
}
