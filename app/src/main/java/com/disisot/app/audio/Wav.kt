package com.disisot.app.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Formato y ubicación de las muestras dentro de un WAV PCM. */
data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Int,
    val dataLength: Int,
)

/** Lectura y escritura mínima de WAV PCM, sin dependencias de Android (se prueba en la JVM). */
object Wav {
    private const val HEADER_BYTES = 44
    private const val FORMAT_PCM = 1

    /** Lee el encabezado; null si no es un WAV PCM que se pueda recortar. */
    fun parse(bytes: ByteArray): WavInfo? {
        if (bytes.size < 12 || tag(bytes, 0) != "RIFF" || tag(bytes, 8) != "WAVE") return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var format = -1
        var channels = 0
        var sampleRate = 0
        var bits = 0
        var position = 12
        while (position + 8 <= bytes.size) {
            val id = tag(bytes, position)
            val size = buffer.getInt(position + 4)
            val body = position + 8
            if (id == "data") {
                if (format != FORMAT_PCM || channels <= 0 || sampleRate <= 0) return null
                // Un motor que no cerró bien el archivo deja el tamaño en 0 o mayor que el real.
                val length = if (size <= 0 || body + size > bytes.size) bytes.size - body else size
                return WavInfo(sampleRate, channels, bits, body, length)
            }
            if (size < 0) return null
            if (id == "fmt ") {
                if (size < 16 || body + 16 > bytes.size) return null
                format = buffer.getShort(body).toInt() and 0xFFFF
                channels = buffer.getShort(body + 2).toInt() and 0xFFFF
                sampleRate = buffer.getInt(body + 4)
                bits = buffer.getShort(body + 14).toInt() and 0xFFFF
            }
            position = body + size + (size and 1)
        }
        return null
    }

    /** WAV PCM de 16 bits con las muestras dadas (intercaladas si hay más de un canal). */
    fun pcm16(samples: ShortArray, sampleRate: Int, channels: Int = 1): ByteArray {
        val dataLength = samples.size * 2
        val buffer = ByteBuffer.allocate(HEADER_BYTES + dataLength).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + dataLength)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16)
        buffer.putShort(FORMAT_PCM.toShort()).putShort(channels.toShort())
        buffer.putInt(sampleRate).putInt(sampleRate * channels * 2)
        buffer.putShort((channels * 2).toShort()).putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII)).putInt(dataLength)
        samples.forEach { buffer.putShort(it) }
        return buffer.array()
    }

    /**
     * Quita el silencio del inicio de un WAV PCM de 16 bits y deja [keepMs] antes del primer
     * sonido. Los motores de voz agregan 100–300 ms de silencio al principio; sin recortarlo, la
     * voz llegaría tarde a cada tiempo. Si el formato no se puede leer, devuelve el archivo igual.
     *
     * [threshold]: fracción del máximo a partir de la cual una muestra cuenta como sonido.
     */
    fun trimLeadingSilence(bytes: ByteArray, threshold: Float = 0.02f, keepMs: Int = 10): ByteArray {
        val info = parse(bytes) ?: return bytes
        if (info.bitsPerSample != 16) return bytes
        val frameBytes = info.channels * 2
        val frames = info.dataLength / frameBytes
        val limit = (threshold * Short.MAX_VALUE).toInt()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun sample(frame: Int, channel: Int): Short = buffer.getShort(info.dataOffset + frame * frameBytes + channel * 2)
        val firstSound = (0 until frames).firstOrNull { frame ->
            (0 until info.channels).any { abs(sample(frame, it).toInt()) > limit }
        } ?: return bytes
        val start = (firstSound - info.sampleRate * keepMs / 1000).coerceAtLeast(0)
        if (start == 0) return bytes
        val samples = ShortArray((frames - start) * info.channels) { i ->
            buffer.getShort(info.dataOffset + start * frameBytes + i * 2)
        }
        return pcm16(samples, info.sampleRate, info.channels)
    }

    private fun tag(bytes: ByteArray, offset: Int) = String(bytes, offset, 4, Charsets.US_ASCII)
}

/**
 * Clic de metrónomo tipo claves: dos tonos que se apagan en ~40 ms. El acentuado (tiempos 1 y 5)
 * es más agudo y más fuerte, para orientarse en el compás sin mirar la pantalla.
 */
object Click {
    const val SAMPLE_RATE = 44_100
    const val DURATION_MS = 45

    fun samples(accent: Boolean, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val count = sampleRate * DURATION_MS / 1000
        val pitch = if (accent) 2_000.0 else 1_500.0
        val peak = if (accent) 0.9 else 0.6
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val envelope = exp(-t / DECAY_S)
            val wave = 0.7 * sin(2 * PI * pitch * t) + 0.3 * sin(2 * PI * pitch * 1.5 * t)
            (wave * envelope * peak * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    fun wav(accent: Boolean): ByteArray = Wav.pcm16(samples(accent), SAMPLE_RATE)

    private const val DECAY_S = 0.009
}
