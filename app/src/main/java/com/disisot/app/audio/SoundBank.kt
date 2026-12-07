package com.disisot.app.audio

import com.disisot.app.domain.rhythm.RhythmPattern
import com.disisot.app.domain.rhythm.RhythmSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un sonido listo para mezclar: muestras mono a la frecuencia de salida, ganancia por canal
 * (volumen y lugar en el estéreo) y, para la voz, en qué muestra cae el "golpe" de la palabra.
 *
 * [choke]: los sonidos del mismo grupo se cortan entre sí (el bajo toca una nota a la vez).
 */
class SoundSample(
    val data: FloatArray,
    val gainLeft: Float,
    val gainRight: Float,
    val choke: Int = NO_CHOKE,
    /** Muestras desde el inicio hasta el punto que debe caer en el tiempo (0 = el inicio). */
    val alignFrames: Int = 0,
) {
    companion object {
        const val NO_CHOKE = -1
        const val BASS_CHOKE = 1

        /** Ganancias por canal para un volumen [level] y un lugar [pan] (-1 izquierda … 1 derecha). */
        fun panned(data: FloatArray, level: Float, pan: Float, choke: Int = NO_CHOKE, alignFrames: Int = 0): SoundSample {
            // Ley de potencia constante, con el centro en 1 (no en 0.71) para que el volumen no cambie al centrar.
            val angle = (pan.coerceIn(-1f, 1f) + 1) * PI / 4
            val left = (cos(angle) * sqrt(2.0) * level).toFloat()
            val right = (sin(angle) * sqrt(2.0) * level).toFloat()
            return SoundSample(data, left, right, choke, alignFrames)
        }
    }
}

/** Volumen y lugar de cada instrumento en la mezcla. Todos los golpes vienen con el pico en 1. */
object SoundLevels {
    /** La voz llega justo al codo del limitador: se oye clara y no se deforma. */
    const val VOICE = 0.8f

    /** Al volumen por defecto, la música sola queda por debajo de 0.8: el limitador solo actúa al máximo. */
    fun level(sound: RhythmSound): Float = when (sound) {
        RhythmSound.CLAVE -> 0.44f
        RhythmSound.BELL_LOW -> 0.33f
        RhythmSound.BELL_HIGH -> 0.29f
        RhythmSound.CONGA_HEEL -> 0.26f
        RhythmSound.CONGA_TIP -> 0.18f
        RhythmSound.CONGA_SLAP -> 0.37f
        RhythmSound.CONGA_OPEN -> 0.46f
        RhythmSound.TUMBA_OPEN -> 0.48f
        else -> 0.52f
    }

    /** Como en un escenario: campana a la izquierda, clave a la derecha, congas abiertas y el bajo al centro. */
    fun pan(sound: RhythmSound): Float = when (sound) {
        RhythmSound.CLAVE -> 0.35f
        RhythmSound.BELL_LOW, RhythmSound.BELL_HIGH -> -0.4f
        RhythmSound.CONGA_HEEL, RhythmSound.CONGA_TIP, RhythmSound.CONGA_SLAP, RhythmSound.CONGA_OPEN -> -0.15f
        RhythmSound.TUMBA_OPEN -> 0.2f
        else -> 0f
    }
}

/**
 * Los sonidos de una práctica: los del patrón y los números de la cuenta (voz o clic).
 *
 * La cuenta se puede cambiar mientras suena ([setWords]): la práctica empieza con el clic y pasa a
 * la voz en cuanto el teléfono la termina de preparar (la primera vez tarda unos segundos).
 */
class SoundBank(
    val sampleRate: Int,
    private val sounds: Map<RhythmSound, SoundSample>,
    /** Un sonido por tiempo de la cuenta (1..N); se repiten si la cuenta es más larga. */
    words: List<SoundSample>,
) {
    @Volatile private var words: List<SoundSample> = words

    fun sound(sound: RhythmSound): SoundSample? = sounds[sound]

    fun word(count: Int): SoundSample? {
        val current = words
        return if (current.isEmpty()) null else current[Math.floorMod(count - 1, current.size)]
    }

    /** Pone las palabras "uno" … "ocho" ya a [sampleRate]; null = el clic con acento en 1 y 5. */
    fun setWords(words: List<FloatArray>?) {
        this.words = countSamples(sampleRate, words)
    }

    companion object {
        /** Sintetiza los instrumentos de [pattern] y prepara la cuenta (ver [setWords]). */
        fun build(sampleRate: Int, pattern: RhythmPattern?, words: List<FloatArray>?): SoundBank {
            val sounds = pattern?.sounds.orEmpty().associateWith { sound ->
                SoundSample.panned(
                    data = Instruments.render(sound, sampleRate),
                    level = SoundLevels.level(sound),
                    pan = SoundLevels.pan(sound),
                    choke = if (sound.bass) SoundSample.BASS_CHOKE else SoundSample.NO_CHOKE,
                )
            }
            return SoundBank(sampleRate, sounds, countSamples(sampleRate, words))
        }

        private fun countSamples(sampleRate: Int, words: List<FloatArray>?): List<SoundSample> {
            if (words != null) {
                return words.map { SoundSample.panned(it, SoundLevels.VOICE, 0f, alignFrames = Onset.alignment(it, sampleRate)) }
            }
            val plain = Click.samples(accent = false, sampleRate = sampleRate).toFloats()
            val accent = Click.samples(accent = true, sampleRate = sampleRate).toFloats()
            return List(8) { SoundSample.panned(if (it == 0 || it == 4) accent else plain, CLICK_LEVEL, 0f) }
        }

        private const val CLICK_LEVEL = 0.7f
    }
}

private fun ShortArray.toFloats() = FloatArray(size) { this[it] / 32_768f }

/** Dónde "cae" una palabra: el inicio de la vocal, no el primer ruido de la consonante. */
object Onset {
    private const val WINDOW_MS = 5
    private const val SEARCH_MS = 300
    private const val FRACTION = 0.5f

    /**
     * Primera muestra en la que la envolvente (máximo en ventanas de 5 ms) llega a la mitad de su
     * máximo dentro de los primeros 300 ms. Al hacer caer ese punto en el tiempo, "cinco" suena a
     * tiempo aunque la "c" empiece antes.
     */
    fun alignment(samples: FloatArray, sampleRate: Int): Int {
        if (samples.isEmpty()) return 0
        val window = (sampleRate * WINDOW_MS / 1000).coerceAtLeast(1)
        val searchEnd = minOf(samples.size, sampleRate * SEARCH_MS / 1000)
        val windows = (searchEnd + window - 1) / window
        val envelope = FloatArray(windows) { w ->
            var peak = 0f
            for (i in w * window until minOf((w + 1) * window, searchEnd)) peak = maxOf(peak, abs(samples[i]))
            peak
        }
        val max = envelope.maxOrNull() ?: return 0
        if (max <= 0f) return 0
        val first = envelope.indexOfFirst { it >= max * FRACTION }
        // Dentro de esa ventana, la primera muestra que pasa el umbral.
        val start = first * window
        for (i in start until minOf(start + window, searchEnd)) if (abs(samples[i]) >= max * FRACTION) return i
        return start
    }
}

/** Utilidades para preparar la voz: pasar a flotante, recortar silencios y cambiar de frecuencia. */
object Samples {
    /**
     * Una palabra de la cuenta, tal como la deja el motor de voz en un WAV, lista para mezclar a
     * [sampleRate]: sin silencio al principio ni al final y con el pico en 1. null si no se puede leer.
     */
    fun voiceWord(wav: ByteArray, sampleRate: Int): FloatArray? {
        val (samples, rate) = fromWav(Wav.trimLeadingSilence(wav)) ?: return null
        if (samples.isEmpty()) return null
        return normalize(resample(trimTrailingSilence(samples, rate), rate, sampleRate))
    }

    /** Muestras PCM de 16 bits (de un WAV) a flotante; si hay varios canales, se promedian. */
    fun fromWav(bytes: ByteArray): Pair<FloatArray, Int>? {
        val info = Wav.parse(bytes) ?: return null
        if (info.bitsPerSample != 16) return null
        val frameBytes = info.channels * 2
        val frames = info.dataLength / frameBytes
        val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(frames) { frame ->
            var sum = 0f
            for (channel in 0 until info.channels) sum += buffer.getShort(info.dataOffset + frame * frameBytes + channel * 2)
            sum / info.channels / 32_768f
        }
        return out to info.sampleRate
    }

    /** Quita el silencio del final (los motores de voz dejan 100–300 ms) y apaga los últimos 10 ms. */
    fun trimTrailingSilence(samples: FloatArray, sampleRate: Int, threshold: Float = 0.01f): FloatArray {
        val peak = samples.maxOfOrNull { abs(it) } ?: return samples
        if (peak <= 0f) return samples
        val limit = peak * threshold
        var last = samples.indexOfLast { abs(it) > limit }
        if (last < 0) return samples
        last = minOf(samples.size - 1, last + sampleRate / 100)
        val out = samples.copyOf(last + 1)
        val fade = minOf(out.size, sampleRate / 100)
        for (i in 0 until fade) out[out.size - 1 - i] *= i.toFloat() / fade
        return out
    }

    /** Lleva el pico a [peak]. */
    fun normalize(samples: FloatArray, peak: Float = 1f): FloatArray {
        val max = samples.maxOfOrNull { abs(it) } ?: return samples
        if (max <= 0f) return samples
        val scale = peak / max
        return FloatArray(samples.size) { samples[it] * scale }
    }

    /** Cambia la frecuencia de muestreo con interpolación cúbica (Hermite): de sobra para voz. */
    fun resample(samples: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to || samples.isEmpty()) return samples
        val ratio = from.toDouble() / to
        val length = ((samples.size - 1) / ratio).toInt() + 1
        fun at(i: Int) = samples[i.coerceIn(0, samples.size - 1)]
        return FloatArray(length) { n ->
            val position = n * ratio
            val i = position.toInt()
            val t = (position - i).toFloat()
            val y0 = at(i - 1)
            val y1 = at(i)
            val y2 = at(i + 1)
            val y3 = at(i + 2)
            val c1 = 0.5f * (y2 - y0)
            val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3
            val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
            ((c3 * t + c2) * t + c1) * t + y1
        }
    }
}
