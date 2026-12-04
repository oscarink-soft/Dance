package com.disisot.app.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WavTest {

    private val rate = 24_000

    /** [silenceMs] de silencio (con un poco de ruido) y luego un tono de 100 ms. */
    private fun word(silenceMs: Int, channels: Int = 1): ShortArray {
        val silent = rate * silenceMs / 1000
        val tone = rate / 10
        return ShortArray((silent + tone) * channels) { i ->
            val frame = i / channels
            if (frame < silent) (if (frame % 2 == 0) 40 else -40).toShort() else (if (frame % 4 < 2) 12_000 else -12_000).toShort()
        }
    }

    private fun samplesOf(wav: ByteArray): ShortArray {
        val info = Wav.parse(wav)!!
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(info.dataLength / 2) { buffer.getShort(info.dataOffset + it * 2) }
    }

    @Test
    fun `escribe un wav pcm que se vuelve a leer igual`() {
        val samples = shortArrayOf(1, -2, 300, -32768, 32767)
        val wav = Wav.pcm16(samples, rate)
        val info = Wav.parse(wav)!!
        assertEquals(rate, info.sampleRate)
        assertEquals(1, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(44, info.dataOffset)
        assertEquals(10, info.dataLength)
        assertEquals(wav.size - 8, ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).getInt(4))
        assertArrayEquals(samples, samplesOf(wav))
    }

    @Test
    fun `recorta el silencio inicial y deja diez milisegundos`() {
        val trimmed = Wav.trimLeadingSilence(Wav.pcm16(word(silenceMs = 250), rate))
        val samples = samplesOf(trimmed)
        val firstLoud = samples.indexOfFirst { abs(it.toInt()) > 1_000 }
        assertEquals(rate * 10 / 1000, firstLoud)
        assertEquals(rate / 10 + firstLoud, samples.size)
    }

    @Test
    fun `respeta los cuadros en estereo`() {
        val trimmed = Wav.trimLeadingSilence(Wav.pcm16(word(silenceMs = 100, channels = 2), rate, channels = 2))
        val info = Wav.parse(trimmed)!!
        assertEquals(2, info.channels)
        val samples = samplesOf(trimmed)
        assertEquals(0, samples.size % 2)
        assertEquals(rate * 10 / 1000 * 2, samples.indexOfFirst { abs(it.toInt()) > 1_000 })
    }

    @Test
    fun `lee el wav aunque tenga otros bloques antes de los datos`() {
        // Algunos motores de voz escriben un bloque LIST (y de tamaño impar, con relleno).
        val plain = Wav.pcm16(word(silenceMs = 200), rate)
        val list = byteArrayOf('L'.code.toByte(), 'I'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte(), 3, 0, 0, 0, 1, 2, 3, 0)
        val withList = plain.copyOfRange(0, 36) + list + plain.copyOfRange(36, plain.size)
        val info = Wav.parse(withList)!!
        assertEquals(36 + list.size + 8, info.dataOffset)
        val trimmed = Wav.trimLeadingSilence(withList)
        assertEquals(rate * 10 / 1000, samplesOf(trimmed).indexOfFirst { abs(it.toInt()) > 1_000 })
    }

    @Test
    fun `tamano de datos sin cerrar se toma hasta el final del archivo`() {
        val wav = Wav.pcm16(word(silenceMs = 50), rate)
        ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).putInt(40, 0)
        assertEquals(wav.size - 44, Wav.parse(wav)!!.dataLength)
    }

    @Test
    fun `sin recorte posible devuelve el mismo archivo`() {
        val silent = Wav.pcm16(ShortArray(2_400), rate)
        assertSame(silent, Wav.trimLeadingSilence(silent))
        val immediate = Wav.pcm16(word(silenceMs = 0), rate)
        assertSame(immediate, Wav.trimLeadingSilence(immediate))
        val notWav = "no es un wav".toByteArray()
        assertSame(notWav, Wav.trimLeadingSilence(notWav))
        assertNull(Wav.parse(notWav))
    }

    @Test
    fun `formato no pcm no se toca`() {
        val wav = Wav.pcm16(word(silenceMs = 100), rate)
        ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN).putShort(20, 3) // float
        assertNull(Wav.parse(wav))
        assertSame(wav, Wav.trimLeadingSilence(wav))
    }

    @Test
    fun `el clic suena de inmediato y se apaga`() {
        val click = Click.samples(accent = false)
        assertEquals(Click.SAMPLE_RATE * Click.DURATION_MS / 1000, click.size)
        val firstMs = click.take(Click.SAMPLE_RATE / 1000).maxOf { abs(it.toInt()) }
        val lastMs = click.takeLast(Click.SAMPLE_RATE / 1000).maxOf { abs(it.toInt()) }
        assertTrue("sin ataque: $firstMs", firstMs > 10_000)
        assertTrue("no se apaga: $lastMs", lastMs < 300)
    }

    @Test
    fun `el clic acentuado es mas fuerte`() {
        val normal = Click.samples(accent = false).maxOf { abs(it.toInt()) }
        val accent = Click.samples(accent = true).maxOf { abs(it.toInt()) }
        assertTrue("$accent <= $normal", accent > normal * 1.3)
        assertEquals(Click.SAMPLE_RATE, Wav.parse(Click.wav(accent = true))!!.sampleRate)
    }
}
