package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class VideoSyncTest {

    private val duration = 4_800L

    @Test
    fun `solo reproduce mientras se baila`() {
        val sync = VideoSync()
        for (phase in SessionPhase.entries) {
            val command = sync.decide(phase, targetMs = 1_000, speed = 1f, positionMs = 1_000, durationMs = duration, nowMs = 0)
            assertEquals(phase.name, phase == SessionPhase.DANCING, command.play)
        }
    }

    @Test
    fun `alineado no salta ni corrige`() {
        val command = VideoSync().decide(SessionPhase.DANCING, 2_000, 0.75f, 2_010, duration, 0)
        assertNull(command.seekToMs)
        assertEquals(0.75f, command.speed)
    }

    @Test
    fun `desfase pequeno se corrige con la velocidad sin saltar`() {
        val sync = VideoSync()
        val behind = sync.decide(SessionPhase.DANCING, targetMs = 2_100, speed = 1f, positionMs = 2_000, durationMs = duration, nowMs = 0)
        assertNull(behind.seekToMs)
        assertEquals(1.1f, behind.speed, 0.001f)
        val ahead = sync.decide(SessionPhase.DANCING, targetMs = 2_000, speed = 0.5f, positionMs = 2_060, durationMs = duration, nowMs = 16)
        assertNull(ahead.seekToMs)
        assertEquals(0.5f * 0.94f, ahead.speed, 0.001f)
    }

    @Test
    fun `desfase grande salta y espera antes de volver a saltar`() {
        val sync = VideoSync()
        assertEquals(3_000L, sync.decide(SessionPhase.DANCING, 3_000, 1f, 1_000, duration, nowMs = 0).seekToMs)
        // El reproductor tarda en llegar: no se vuelve a pedir el salto en cada cuadro.
        assertNull(sync.decide(SessionPhase.DANCING, 3_100, 1f, 1_000, duration, nowMs = 100).seekToMs)
        assertEquals(3_500L, sync.decide(SessionPhase.DANCING, 3_500, 1f, 1_000, duration, nowMs = 500).seekToMs)
    }

    @Test
    fun `el cruce del bucle no cuenta como desfase`() {
        // La sesión ya volvió a empezar (10 ms) y el video está a punto de hacerlo (4 790 ms).
        val command = VideoSync().decide(SessionPhase.DANCING, targetMs = 10, speed = 1f, positionMs = 4_790, durationMs = duration, nowMs = 0)
        assertNull(command.seekToMs)
        assertEquals(1f, command.speed)
    }

    @Test
    fun `quieto se coloca exacto en la pose donde se retoma`() {
        val sync = VideoSync()
        val command = sync.decide(SessionPhase.COUNT_IN, targetMs = 2_400, speed = 1f, positionMs = 2_340, durationMs = duration, nowMs = 0)
        assertFalse(command.play)
        assertEquals(2_400L, command.seekToMs)
        assertNull(sync.decide(SessionPhase.COUNT_IN, 2_400, 1f, 2_400, duration, nowMs = 16).seekToMs)
    }

    @Test
    fun `el tiempo de la leccion se ajusta a la duracion real del video`() {
        val command = VideoSync().decide(SessionPhase.WAITING, targetMs = 4_850, speed = 1f, positionMs = 0, durationMs = 4_800, nowMs = 0)
        assertEquals("4 850 ms en un video de 4 800 ms es el 50", 50L, command.seekToMs)
    }

    @Test
    fun `diferencia circular`() {
        assertEquals(20L, circularDifference(10, 4_790, 4_800))
        assertEquals(-20L, circularDifference(4_790, 10, 4_800))
        assertEquals(100L, circularDifference(200, 100, 4_800))
    }
}
