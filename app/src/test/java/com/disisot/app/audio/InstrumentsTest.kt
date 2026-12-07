package com.disisot.app.audio

import com.disisot.app.domain.rhythm.RhythmSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentsTest {

    private val rate = 48_000

    @Test
    fun `cada instrumento tiene el pico en 1 y empieza y termina en silencio`() {
        for (sound in RhythmSound.entries) {
            val samples = Instruments.render(sound, rate)
            assertTrue(sound.name, samples.all { it.isFinite() })
            assertEquals(sound.name, 1f, samples.maxOf { abs(it) }, 1e-4f)
            // Sin chasquido al empezar ni al cortarse.
            assertTrue("$sound inicio ${samples[0]}", abs(samples[0]) < 0.05f)
            assertTrue("$sound final", abs(samples.last()) < 1e-3f)
        }
    }

    @Test
    fun `los golpes se apagan rapido y el bajo dura`() {
        fun lengthMs(sound: RhythmSound): Double {
            val samples = Instruments.render(sound, rate)
            val last = samples.indexOfLast { abs(it) > 0.01f }
            return last * 1_000.0 / rate
        }
        assertTrue(lengthMs(RhythmSound.CLAVE) < 200)
        assertTrue(lengthMs(RhythmSound.CONGA_TIP) < 120)
        assertTrue(lengthMs(RhythmSound.CONGA_HEEL) < 160)
        assertTrue(lengthMs(RhythmSound.CONGA_OPEN) in 300.0..800.0)
        assertTrue(lengthMs(RhythmSound.BELL_HIGH) < lengthMs(RhythmSound.BELL_LOW))
        assertTrue(lengthMs(RhythmSound.BASS_A2) > 2_000)
    }

    /** Energía de [samples] en la frecuencia [freq] (una sola componente de Fourier). */
    private fun energyAt(samples: FloatArray, freq: Double, length: Int = rate / 5): Double {
        var re = 0.0
        var im = 0.0
        for (i in 0 until minOf(length, samples.size)) {
            val angle = 2 * PI * freq * i / rate
            re += samples[i] * cos(angle)
            im += samples[i] * sin(angle)
        }
        return sqrt(re * re + im * im)
    }

    @Test
    fun `el bajo toca la nota que dice y la conga va mas aguda que la tumbadora`() {
        for (sound in listOf(RhythmSound.BASS_A2, RhythmSound.BASS_B2, RhythmSound.BASS_E2, RhythmSound.BASS_E3)) {
            val freq = Instruments.bassFrequency(sound)
            val samples = Instruments.render(sound, rate)
            val onNote = energyAt(samples, freq)
            assertTrue(sound.name, onNote > 3 * energyAt(samples, freq * 1.06)) // un semitono más arriba
        }
        val conga = Instruments.render(RhythmSound.CONGA_OPEN, rate)
        val tumba = Instruments.render(RhythmSound.TUMBA_OPEN, rate)
        assertTrue(energyAt(conga, 220.0) > energyAt(conga, 164.81))
        assertTrue(energyAt(tumba, 164.81) > energyAt(tumba, 220.0))
    }

    @Test
    fun `siempre suenan igual`() {
        for (sound in RhythmSound.entries) {
            assertArrayEquals(sound.name, Instruments.render(sound, rate), Instruments.render(sound, rate), 0f)
        }
    }

    @Test
    fun `a 44_1 kHz tambien`() {
        val samples = Instruments.render(RhythmSound.CLAVE, 44_100)
        assertTrue(samples.size in 9_000..10_000)
        assertEquals(1f, samples.maxOf { abs(it) }, 1e-4f)
    }
}
