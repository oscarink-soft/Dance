package com.disisot.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SamplesTest {

    @Test
    fun `el punto de apoyo de una palabra es el inicio de la vocal`() {
        val rate = 48_000
        val random = Random(1)
        val silence = rate / 100 // 10 ms
        val consonant = rate * 50 / 1_000
        val word = FloatArray(silence + consonant + rate / 5) { i ->
            when {
                i < silence -> 0f
                i < silence + consonant -> random.nextFloat() * 0.3f - 0.15f // "s", "c"
                else -> (0.9 * sin(2 * PI * 200 * (i - silence - consonant) / rate)).toFloat()
            }
        }
        val align = Onset.alignment(word, rate)
        val vowelStart = silence + consonant
        assertTrue("apoyo en $align, vocal en $vowelStart", abs(align - vowelStart) < rate * 3 / 1_000)
        assertEquals(0, Onset.alignment(FloatArray(100), rate))
    }

    @Test
    fun `cambia la frecuencia sin cambiar el tono ni la duracion`() {
        val from = 24_000
        val tone = FloatArray(from / 2) { (0.5 * sin(2 * PI * 440 * it / from)).toFloat() }
        val up = Samples.resample(tone, from, 48_000)
        assertEquals(tone.size * 2 - 1, up.size)
        for (i in 100 until up.size - 100 step 37) {
            assertEquals(0.5 * sin(2 * PI * 440 * i / 48_000.0), up[i].toDouble(), 0.01)
        }
        val down = Samples.resample(tone, from, 22_050)
        assertEquals(tone.size * 22_050.0 / from, down.size.toDouble(), 2.0)
    }

    @Test
    fun `recorta el silencio final y apaga el corte`() {
        val rate = 24_000
        val sound = FloatArray(rate) { if (it < rate / 4) 0.5f * (if (it % 2 == 0) 1 else -1) else 0.001f }
        val trimmed = Samples.trimTrailingSilence(sound, rate)
        assertEquals(rate / 4 + rate / 100, trimmed.size)
        assertEquals(0f, trimmed.last(), 0f)
    }

    @Test
    fun `lee un wav de 16 bits estereo como mono flotante`() {
        val wav = Wav.pcm16(shortArrayOf(16_384, 0, -32_768, -32_768), 22_050, channels = 2)
        val (samples, rate) = Samples.fromWav(wav)!!
        assertEquals(22_050, rate)
        assertEquals(2, samples.size)
        assertEquals(0.25f, samples[0], 1e-4f)
        assertEquals(-1f, samples[1], 1e-4f)
    }
}
