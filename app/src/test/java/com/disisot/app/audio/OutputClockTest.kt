package com.disisot.app.audio

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputClockTest {

    private val rate = 48_000

    /**
     * Una salida cuyo reloj va [ppm] partes por millón más rápido que el del teléfono, con
     * [latencyMs] de latencia y marcas con [jitterUs] µs de error. Devuelve el instante real
     * (ns) en el que de verdad se oye el cuadro [frame].
     */
    private class FakeOutput(val rate: Int, val ppm: Double, val latencyMs: Double, val startNs: Long = 1_000_000_000L) {
        fun trueNs(frame: Long): Double = startNs + latencyMs * 1e6 + frame * 1e9 / (rate * (1 + ppm / 1e6))
    }

    private fun feed(clock: OutputClock, output: FakeOutput, seconds: Int, jitterUs: Double, random: Random, from: Int = 0) {
        for (half in from * 2 until (from + seconds) * 2) {
            val frame = half * rate / 2L
            val noise = (random.nextDouble() * 2 - 1) * jitterUs * 1_000
            clock.onTimestamp(frame, (output.trueNs(frame) + noise).toLong())
        }
    }

    @Test
    fun `sigue la deriva del reloj de audio durante 10 minutos con error menor a 1 ms`() {
        for (ppm in listOf(-80.0, 0.0, 60.0)) {
            val output = FakeOutput(rate, ppm, latencyMs = 42.0)
            val clock = OutputClock(rate)
            val random = Random(7)
            for (minute in 0 until 10) {
                feed(clock, output, 60, jitterUs = 500.0, random = random, from = minute * 60)
                // Cuadros que se van a escribir ahora: un poco por delante de la última marca.
                val ahead = (minute + 1) * 60L * rate + rate / 10
                val error = abs(clock.presentationNs(ahead) - output.trueNs(ahead)) / 1e6
                assertTrue("deriva $ppm ppm, minuto ${minute + 1}: error $error ms", error < 1.0)
            }
            assertEquals(ppm, clock.driftPpm, 15.0)
        }
    }

    @Test
    fun `sin marcas suficientes usa la frecuencia nominal`() {
        val clock = OutputClock(rate)
        assertFalse(clock.isReady)
        clock.onTimestamp(4_800, 2_000_000_000)
        assertTrue(clock.isReady)
        assertEquals(2_000_000_000.0 + 1e9, clock.presentationNs(4_800 + 48_000L), 1.0)
    }

    @Test
    fun `una marca suelta mala no mueve nada y dos iguales indican que cambio la salida`() {
        val clock = OutputClock(rate)
        val speaker = FakeOutput(rate, 0.0, latencyMs = 40.0)
        feed(clock, speaker, 5, jitterUs = 0.0, random = Random(1))
        val frame = 6L * rate
        val before = clock.presentationNs(frame)

        // Una marca 80 ms corrida, una sola vez: se ignora.
        clock.onTimestamp(5L * rate, (speaker.trueNs(5L * rate) + 80e6).toLong())
        assertEquals(before, clock.presentationNs(frame), 1e3)
        clock.onTimestamp(5L * rate + rate / 2, speaker.trueNs(5L * rate + rate / 2).toLong())
        assertEquals(before, clock.presentationNs(frame), 1e5)

        // Se conecta una bocina Bluetooth: 200 ms más de latencia, de ahí en adelante.
        val bluetooth = FakeOutput(rate, 0.0, latencyMs = 240.0)
        clock.onTimestamp(6L * rate, bluetooth.trueNs(6L * rate).toLong())
        clock.onTimestamp(6L * rate + rate / 2, bluetooth.trueNs(6L * rate + rate / 2).toLong())
        val later = 7L * rate
        assertEquals(bluetooth.trueNs(later), clock.presentationNs(later), 0.2e6)
    }
}
