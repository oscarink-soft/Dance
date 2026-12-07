package com.disisot.app.audio

import com.disisot.app.domain.rhythm.RhythmSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Instrumentos sintetizados (sin archivos de audio ni licencias). Cada golpe se calcula una vez,
 * al abrir la práctica, como muestras mono en [-1, 1] con el pico en 1; el volumen de cada uno en
 * la mezcla lo pone [SoundLevels].
 *
 * Los tambores y la campana se arman con parciales (senos que se apagan a distinto ritmo) más un
 * poco de ruido filtrado para el golpe. El ruido sale de una semilla fija: el mismo golpe suena
 * igual en cada práctica y en las pruebas.
 */
object Instruments {

    /** Afinación: conga en La3 y tumbadora en Mi3, dentro de la tonalidad del bajo (La menor). */
    private const val CONGA_HZ = 220.0
    private const val TUMBA_HZ = 164.81

    /** Nota de cada sonido del bajo, en Hz. */
    fun bassFrequency(sound: RhythmSound): Double = when (sound) {
        RhythmSound.BASS_A2 -> 110.0
        RhythmSound.BASS_B2 -> 123.47
        RhythmSound.BASS_E2 -> 82.41
        RhythmSound.BASS_E3 -> 164.81
        else -> error("$sound no es del bajo")
    }

    fun render(sound: RhythmSound, sampleRate: Int): FloatArray = when (sound) {
        RhythmSound.CLAVE -> clave(sampleRate)
        RhythmSound.BELL_LOW -> bell(sampleRate, mouth = true)
        RhythmSound.BELL_HIGH -> bell(sampleRate, mouth = false)
        RhythmSound.CONGA_HEEL -> congaHeel(sampleRate)
        RhythmSound.CONGA_TIP -> congaTip(sampleRate)
        RhythmSound.CONGA_SLAP -> congaSlap(sampleRate)
        RhythmSound.CONGA_OPEN -> drumOpen(sampleRate, CONGA_HZ, sustain = 1.0, seed = 11)
        RhythmSound.TUMBA_OPEN -> drumOpen(sampleRate, TUMBA_HZ, sustain = 1.15, seed = 12)
        else -> bass(sampleRate, bassFrequency(sound))
    }

    /** Dos palitos de madera dura: un tono agudo muy corto con un chasquido al principio. */
    private fun clave(sr: Int): FloatArray = Synth(sr, 0.22).apply {
        partial(2_480.0, 1.0, decay = 0.040)
        partial(2_495.0, 0.25, decay = 0.030) // la madera no es perfecta: un leve batido
        partial(6_850.0, 0.12, decay = 0.008)
        noise(0.45, decay = 0.0015, filter = Biquad.bandPass(sr, 3_200.0, 0.8), seed = 1)
    }.finish()

    /**
     * Campana de bongó golpeada con un palo. Los parciales no son armónicos (eso la hace sonar a
     * metal). En la boca suena más grave y abierta; en el cuello, más aguda y corta.
     */
    private fun bell(sr: Int, mouth: Boolean): FloatArray = Synth(sr, if (mouth) 0.55 else 0.32).apply {
        val partials = listOf(
            Triple(587.0, 1.0, 0.150),
            Triple(845.0, 0.85, 0.110),
            Triple(1_368.0, 0.32, 0.060),
            Triple(1_986.0, 0.26, 0.045),
            Triple(2_940.0, 0.14, 0.025),
        )
        partials.forEachIndexed { index, (freq, amp, decay) ->
            val brightness = if (mouth) amp else amp * (0.45 + 0.25 * index)
            val length = if (mouth) decay else decay * 0.45
            partial(freq, brightness, decay = length)
            partial(freq * 1.006, brightness * 0.35, decay = length * 0.8)
        }
        noise(if (mouth) 0.35 else 0.5, decay = 0.0018, filter = Biquad.bandPass(sr, 4_500.0, 0.9), seed = if (mouth) 2 else 3)
    }.finish()

    /**
     * Tono abierto de un tambor de parche: los modos de una membrana (1, 1.59, 2.14, 2.65 veces la
     * fundamental) con la afinación que baja un poco justo después del golpe.
     */
    private fun drumOpen(sr: Int, freq: Double, sustain: Double, seed: Int): FloatArray = Synth(sr, 0.75).apply {
        val modes = listOf(1.0 to 1.0, 1.59 to 0.42, 2.14 to 0.22, 2.65 to 0.12, 3.16 to 0.06)
        modes.forEachIndexed { index, (ratio, amp) ->
            partial(freq * ratio, amp, decay = 0.20 * sustain / (1 + 0.55 * index), glide = 1.07, glideTime = 0.025)
        }
        noise(0.30, decay = 0.004, filter = Biquad.lowPass(sr, 2_200.0, 0.7), seed = seed)
    }.finish()

    /** Golpe seco: un chasquido brillante y corto sobre el tono del tambor. */
    private fun congaSlap(sr: Int): FloatArray = Synth(sr, 0.30).apply {
        noise(1.0, decay = 0.016, filter = Biquad.bandPass(sr, 1_900.0, 0.9), seed = 4)
        noise(0.55, decay = 0.005, filter = Biquad.highPass(sr, 3_500.0, 0.7), seed = 5)
        partial(CONGA_HZ * 1.59, 0.45, decay = 0.045, glide = 1.05, glideTime = 0.01)
        partial(CONGA_HZ * 2.65, 0.40, decay = 0.035)
        partial(CONGA_HZ * 3.90, 0.30, decay = 0.025)
        partial(CONGA_HZ, 0.30, decay = 0.050)
    }.finish()

    /** Talón de la mano: un golpe grave y apagado. */
    private fun congaHeel(sr: Int): FloatArray = Synth(sr, 0.18).apply {
        partial(CONGA_HZ * 0.95, 1.0, decay = 0.032)
        partial(CONGA_HZ * 1.59, 0.22, decay = 0.018)
        noise(0.45, decay = 0.008, filter = Biquad.lowPass(sr, 700.0, 0.7), seed = 6)
    }.finish()

    /** Punta de los dedos: un toque suave y corto. */
    private fun congaTip(sr: Int): FloatArray = Synth(sr, 0.14).apply {
        partial(CONGA_HZ * 2.14, 0.55, decay = 0.018)
        partial(CONGA_HZ, 0.40, decay = 0.026)
        noise(0.60, decay = 0.006, filter = Biquad.bandPass(sr, 2_600.0, 1.0), seed = 7)
    }.finish()

    /**
     * Bajo pulsado, redondo (como un baby bass): armónicos que se apagan antes cuanto más agudos.
     * El 2.º y 3.º armónico llevan buena parte del sonido: así el bajo se oye también en la
     * bocina del teléfono, que casi no da graves. Dura 4 s; el mezclador lo corta con la nota
     * siguiente.
     */
    private fun bass(sr: Int, freq: Double): FloatArray = Synth(sr, 4.0, endFadeS = 0.08).apply {
        var harmonic = 1
        while (harmonic <= 12 && freq * harmonic < minOf(3_500.0, sr / 2.2)) {
            val amp = when (harmonic) {
                1 -> 1.0
                2 -> 0.55
                3 -> 0.28
                4 -> 0.14
                else -> 0.5 / (harmonic * harmonic)
            }
            // Los agudos se apagan mucho antes que la fundamental: suena pulsado, no a órgano.
            partial(freq * harmonic, amp, decay = 1.0 / (1 + 0.9 * (harmonic - 1)), attack = 0.005)
            harmonic++
        }
        noise(0.12, decay = 0.012, filter = Biquad.lowPass(sr, 320.0, 0.7), seed = 8)
    }.finish()
}

/** Ayuda para armar un golpe sumando parciales y ruido. */
private class Synth(private val sr: Int, seconds: Double, private val endFadeS: Double = 0.005) {
    private val data = DoubleArray((sr * seconds).toInt())

    /**
     * Un seno que se apaga con constante [decay] (s). [glide]: la frecuencia empieza [glide] veces
     * más alta y baja a [freq] en ~[glideTime] s (el parche se tensa con el golpe).
     */
    fun partial(freq: Double, amp: Double, decay: Double, attack: Double = 0.0008, glide: Double = 1.0, glideTime: Double = 0.02) {
        if (freq >= sr / 2.0) return
        var phase = 0.0
        val step = 2 * PI / sr
        for (i in data.indices) {
            val t = i.toDouble() / sr
            val envelope = attackRamp(t, attack) * exp(-t / decay)
            if (envelope < 1e-5 && t > attack) break
            val f = if (glide == 1.0) freq else freq * (1 + (glide - 1) * exp(-t / glideTime))
            data[i] += amp * envelope * sin(phase)
            phase += step * f
        }
    }

    /** Ruido blanco filtrado que se apaga con constante [decay] (s). */
    fun noise(amp: Double, decay: Double, filter: Biquad?, seed: Int, attack: Double = 0.0003) {
        val random = Random(seed)
        filter?.reset()
        for (i in data.indices) {
            val t = i.toDouble() / sr
            val envelope = attackRamp(t, attack) * exp(-t / decay)
            if (envelope < 1e-5 && t > attack) break
            val white = random.nextDouble(-1.0, 1.0)
            val value = filter?.process(white) ?: white
            data[i] += amp * envelope * value
        }
    }

    /** Normaliza el pico a 1 y apaga el final, para que no haya chasquidos. */
    fun finish(): FloatArray {
        val fade = (endFadeS * sr).toInt().coerceAtLeast(1)
        for (i in 0 until minOf(fade, data.size)) {
            val index = data.size - 1 - i
            data[index] *= i.toDouble() / fade
        }
        val peak = data.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        return FloatArray(data.size) { (data[it] / peak).toFloat() }
    }

    private fun attackRamp(t: Double, attack: Double): Double =
        if (t >= attack) 1.0 else 0.5 - 0.5 * cos(PI * t / attack)
}

/** Filtro de segundo orden (fórmulas de R. Bristow-Johnson). */
internal class Biquad private constructor(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }

    fun process(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x
        y2 = y1; y1 = y
        return y
    }

    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

        private fun alpha(sr: Int, freq: Double, q: Double): Pair<Double, Double> {
            val w = 2 * PI * freq / sr
            return cos(w) to sin(w) / (2 * q)
        }

        fun lowPass(sr: Int, freq: Double, q: Double = 1 / sqrt(2.0)): Biquad {
            val (c, a) = alpha(sr, freq, q)
            return make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + a, -2 * c, 1 - a)
        }

        fun highPass(sr: Int, freq: Double, q: Double = 1 / sqrt(2.0)): Biquad {
            val (c, a) = alpha(sr, freq, q)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + a, -2 * c, 1 - a)
        }

        /** Pasabanda con ganancia 1 en el centro. */
        fun bandPass(sr: Int, freq: Double, q: Double): Biquad {
            val (c, a) = alpha(sr, freq, q)
            return make(a, 0.0, -a, 1 + a, -2 * c, 1 - a)
        }
    }
}
