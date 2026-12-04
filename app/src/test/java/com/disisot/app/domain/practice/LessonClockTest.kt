package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LessonClockTest {

    @Test
    fun `avanza con el tiempo real a velocidad normal`() {
        val clock = LessonClock()
        clock.start(nowMs = 1_000, fromPositionMs = 0)
        assertEquals(500L, clock.position(1_500))
    }

    @Test
    fun `puede empezar en negativo para la entrada`() {
        val clock = LessonClock()
        clock.start(nowMs = 0, fromPositionMs = -2_400)
        assertEquals(-2_400L, clock.position(0))
        assertEquals(0L, clock.position(2_400))
    }

    @Test
    fun `en pausa no avanza`() {
        val clock = LessonClock()
        clock.start(0, 0)
        clock.pause(700)
        assertFalse(clock.isRunning)
        assertEquals(700L, clock.position(5_000))
    }

    @Test
    fun `cambiar la velocidad conserva la posicion y cambia el ritmo`() {
        val clock = LessonClock()
        clock.start(0, 0)
        clock.setSpeed(0.5f, 1_000)
        assertEquals(1_000L, clock.position(1_000))
        assertEquals(1_500L, clock.position(2_000))
        clock.setSpeed(0.75f, 2_000)
        assertEquals(2_250L, clock.position(3_000))
    }
}
