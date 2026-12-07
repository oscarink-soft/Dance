package com.disisot.app.audio

import com.disisot.app.domain.practice.SoundTimeline
import com.disisot.app.domain.rhythm.RhythmPattern
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.tanh

/** Qué suena y a qué volumen (0..1). Lo elige la persona en el panel Sonido. */
data class MixSettings(
    val music: Boolean = true,
    val voice: Boolean = true,
    val musicVolume: Float = DEFAULT_MUSIC_VOLUME,
    val voiceVolume: Float = DEFAULT_VOICE_VOLUME,
) {
    companion object {
        const val DEFAULT_MUSIC_VOLUME = 0.8f
        const val DEFAULT_VOICE_VOLUME = 1f
    }
}

enum class TriggerKind { HIT, FINALE, COUNT }

/** [tag]: el [com.disisot.app.domain.rhythm.RhythmSound] del golpe, o el número (Int) de la cuenta. */
fun interface TriggerListener {
    fun onTrigger(kind: TriggerKind, tag: Any, frame: Long)
}

/**
 * Arma el audio de la práctica, bloque a bloque: el ritmo del patrón, la cuenta hablada encima,
 * el "ducking" (la música baja mientras habla la voz) y un limitador suave para que nada sature.
 *
 * Quien lo usa (el hilo de audio, o una prueba) le dice para cada bloque en qué instante real
 * sonará su primera muestra; con [SoundTimeline] el mezclador calcula qué tiempo de la lección es
 * cada muestra y coloca cada golpe en la muestra exacta. Así el sonido sigue al mismo reloj que la
 * pantalla, a cualquier velocidad.
 *
 * - Pausa o salir del cuadro (el reloj se detiene): no hay golpes nuevos y la música se apaga en
 *   0.3 s; al terminar, en 1.5 s, dejando sonar el golpe final.
 * - Un salto del reloj (empieza una entrada, [SoundTimeline.generation]): lo que sonaba se corta
 *   suave y el ritmo se ubica en la nueva posición.
 * - Un cambio de velocidad no salta: los golpes que siguen caen donde corresponde.
 *
 * No reserva memoria al mezclar (el hilo de audio no debe esperar al recolector de basura).
 */
class PracticeMixer(
    private val bank: SoundBank,
    private val pattern: RhythmPattern?,
    bpm: Int,
    private val countsPerCycle: Int,
    private val maxBlock: Int = 1_024,
) {
    private val sampleRate = bank.sampleRate
    private val frameMs = 1_000.0 / sampleRate
    private val beatMs = 60_000.0 / bpm
    private val slotMs = beatMs / (pattern?.slotsPerBeat ?: 1)

    private val voices = Array(MAX_VOICES) { Voice() }
    private var triggerCount = 0L
    private val music = FloatArray(maxBlock * 2)
    private val speech = FloatArray(maxBlock * 2)
    private val speaking = BooleanArray(maxBlock)

    private var generation = Int.MIN_VALUE
    private var nextSlot = 0L
    private var nextBeat = 0L
    private var finaleDone = false

    // Envolventes por muestra.
    private var fade = 0.0
    private var duck = 1.0
    private var musicGain = 0.0
    private var voiceGain = 0.0
    private val duckAttack = coefficient(DUCK_ATTACK_MS)
    private val duckRelease = coefficient(DUCK_RELEASE_MS)
    private val gainSmoothing = coefficient(GAIN_SMOOTHING_MS)

    /** Avisa cada golpe disparado y en qué cuadro absoluto (para las pruebas). */
    var onTrigger: TriggerListener? = null
    private var blockStartFrame = 0L

    /**
     * Mezcla [frames] cuadros estéreo intercalados en [out]. [firstFrameRealMs]: instante real
     * (reloj de uptime, en ms con decimales) en el que se oirá el primer cuadro.
     */
    fun render(out: FloatArray, frames: Int, timeline: SoundTimeline, firstFrameRealMs: Double, settings: MixSettings) {
        require(out.size >= frames * 2) { "El búfer no alcanza" }
        var done = 0
        while (done < frames) {
            val chunk = minOf(maxBlock, frames - done)
            renderChunk(out, done, chunk, timeline, firstFrameRealMs + done * frameMs, settings)
            done += chunk
            blockStartFrame += chunk
        }
    }

    private fun renderChunk(out: FloatArray, offset: Int, frames: Int, timeline: SoundTimeline, realMs: Double, settings: MixSettings) {
        if (timeline.generation != generation) jump(timeline, realMs)
        if (timeline.running) {
            val e0 = timeline.elapsedAt(realMs)
            val perFrame = timeline.speed * frameMs
            schedule(frames, e0, perFrame, timeline, settings)
        }
        music.fill(0f, 0, frames * 2)
        speech.fill(0f, 0, frames * 2)
        speaking.fill(false, 0, frames)
        for (voice in voices) if (voice.active) voice.render(if (voice.speech) speech else music, frames, if (voice.speech) speaking else null)

        val musicTarget = if (settings.music) perceptual(settings.musicVolume) else 0.0
        val voiceTarget = if (settings.voice) perceptual(settings.voiceVolume) else 0.0
        val fadeTarget = if (timeline.running) 1.0 else 0.0
        val fadeStep = if (fadeTarget > fade) {
            1.0 / (FADE_IN_MS * sampleRate / 1_000.0)
        } else {
            1.0 / ((if (timeline.finished) FINISH_FADE_MS else FADE_OUT_MS) * sampleRate / 1_000.0)
        }
        for (i in 0 until frames) {
            fade = if (fadeTarget > fade) minOf(fadeTarget, fade + fadeStep) else maxOf(fadeTarget, fade - fadeStep)
            val duckTarget = if (speaking[i] && voiceTarget > 0.0) DUCK_LEVEL else 1.0
            duck += (duckTarget - duck) * if (duckTarget < duck) duckAttack else duckRelease
            musicGain += (musicTarget - musicGain) * gainSmoothing
            voiceGain += (voiceTarget - voiceGain) * gainSmoothing
            val m = (musicGain * fade * duck).toFloat()
            val v = voiceGain.toFloat()
            out[(offset + i) * 2] = limit(music[i * 2] * m + speech[i * 2] * v)
            out[(offset + i) * 2 + 1] = limit(music[i * 2 + 1] * m + speech[i * 2 + 1] * v)
        }
    }

    /** El reloj saltó: se corta lo que sonaba y el ritmo se ubica en la nueva posición. */
    private fun jump(timeline: SoundTimeline, realMs: Double) {
        generation = timeline.generation
        for (voice in voices) {
            if (!voice.active) continue
            // Si la música ya está casi apagada, se corta sin más; si no, en 20 ms (sin chasquido).
            if (!voice.speech && fade < 0.01) voice.active = false else voice.release(0, ms(JUMP_RELEASE_MS))
        }
        if (timeline.running) fade = 1.0
        val e0 = timeline.elapsedAt(realMs)
        val late = LATE_TOLERANCE_MS * timeline.speed
        nextSlot = maxOf(ceilDiv(timeline.musicFromMs - EDGE_MS, slotMs), ceilDiv(e0 - late, slotMs))
        nextBeat = maxOf(ceilDiv(timeline.voiceFromMs - EDGE_MS, beatMs), ceilDiv(e0 - late, beatMs))
        finaleDone = false
    }

    private fun schedule(frames: Int, e0: Double, perFrame: Double, timeline: SoundTimeline, settings: MixSettings) {
        val late = LATE_TOLERANCE_MS * timeline.speed
        val end = timeline.endMs
        if (pattern != null) {
            val endSlot = end?.let { (it / slotMs).roundToLong() }
            while (endSlot == null || nextSlot < endSlot) {
                val time = nextSlot * slotMs
                val frame = frameFor(time, e0, perFrame)
                if (frame >= frames) break
                val slot = nextSlot++
                if (frame < 0 && e0 - time > late) continue
                if (!settings.music) continue
                val hits = pattern.hitsAt(slot)
                for (index in hits.indices) {
                    val hit = hits[index]
                    val sample = bank.sound(hit.sound) ?: continue
                    trigger(sample, maxOf(frame, 0), 0, hit.gain, TriggerKind.HIT, hit.sound)
                }
            }
            if (endSlot != null && !finaleDone) {
                val time = endSlot * slotMs
                val frame = frameFor(time, e0, perFrame)
                if (frame < frames) {
                    finaleDone = true
                    if (settings.music && (frame >= 0 || e0 - time <= late)) {
                        for (index in pattern.finale.indices) {
                            val sound = pattern.finale[index]
                            val sample = bank.sound(sound) ?: continue
                            trigger(sample, maxOf(frame, 0), 0, FINALE_GAIN, TriggerKind.FINALE, sound)
                        }
                    }
                }
            }
        }
        val endBeat = end?.let { (it / beatMs).roundToLong() }
        while (endBeat == null || nextBeat < endBeat) {
            val beat = nextBeat
            val time = beat * beatMs
            val count = Math.floorMod(beat, countsPerCycle.toLong()).toInt() + 1
            val word = bank.word(count)
            val beatFrame = frameFor(time, e0, perFrame)
            val startFrame = beatFrame - (word?.alignFrames ?: 0)
            if (startFrame >= frames) break
            nextBeat++
            if (word == null || !settings.voice) continue
            if (beatFrame < 0 && e0 - time > late) continue
            trigger(word, maxOf(startFrame, 0), maxOf(-startFrame, 0), 1f, TriggerKind.COUNT, count)
        }
    }

    private fun trigger(sample: SoundSample, frame: Int, skip: Int, gain: Float, kind: TriggerKind, tag: Any) {
        if (skip >= sample.data.size) return
        if (sample.choke != SoundSample.NO_CHOKE) {
            for (voice in voices) {
                if (voice.active && voice.choke == sample.choke) voice.release(frame, ms(CHOKE_RELEASE_MS))
            }
        }
        val voice = voices.firstOrNull { !it.active } ?: voices.minBy { it.remaining() }
        voice.start(sample, frame, skip, gain, speech = kind == TriggerKind.COUNT, order = ++triggerCount)
        onTrigger?.onTrigger(kind, tag, blockStartFrame + frame)
    }

    private fun frameFor(time: Double, e0: Double, perFrame: Double): Int {
        val position = ceil((time - e0) / perFrame - EPSILON)
        return position.coerceIn(Int.MIN_VALUE / 2.0, Int.MAX_VALUE / 2.0).toInt()
    }

    private fun ms(value: Double) = (value * sampleRate / 1_000.0).toInt().coerceAtLeast(1)

    private fun coefficient(timeMs: Double) = 1.0 - exp(-1.0 / (timeMs * sampleRate / 1_000.0))

    /** Una voz de la polifonía: un sonido que se está reproduciendo. */
    private class Voice {
        var active = false
        var speech = false
        var choke = SoundSample.NO_CHOKE
        var order = 0L
        private var data = FloatArray(0)
        private var position = 0
        private var startFrame = 0
        private var left = 0f
        private var right = 0f
        private var releaseAt = -1
        private var releaseLeft = -1
        private var releaseTotal = 1

        fun start(sample: SoundSample, frame: Int, skip: Int, gain: Float, speech: Boolean, order: Long) {
            active = true
            this.speech = speech
            this.order = order
            choke = sample.choke
            data = sample.data
            position = skip
            startFrame = frame
            left = sample.gainLeft * gain
            right = sample.gainRight * gain
            releaseAt = -1
            releaseLeft = -1
        }

        /** Se apaga en [length] muestras a partir del cuadro [frame] del bloque actual. */
        fun release(frame: Int, length: Int) {
            if (releaseLeft >= 0 || (releaseAt in 0..frame)) return
            releaseAt = frame
            releaseTotal = length
        }

        fun remaining(): Int = data.size - position

        fun render(out: FloatArray, frames: Int, marks: BooleanArray?) {
            var i = startFrame
            while (i < frames) {
                if (i == releaseAt) {
                    releaseLeft = releaseTotal
                    releaseAt = -1
                }
                if (position >= data.size || releaseLeft == 0) {
                    active = false
                    break
                }
                var sample = data[position++]
                if (releaseLeft > 0) {
                    sample *= releaseLeft.toFloat() / releaseTotal
                    releaseLeft--
                }
                out[i * 2] += sample * left
                out[i * 2 + 1] += sample * right
                if (marks != null) marks[i] = true
                i++
            }
            if (position >= data.size) active = false
            startFrame = 0
            // Un corte pedido para más adelante sigue pendiente en el próximo bloque.
            if (releaseAt >= frames) releaseAt -= frames
        }
    }

    companion object {
        const val MAX_VOICES = 48
        const val FADE_OUT_MS = 300.0
        const val FINISH_FADE_MS = 1_500.0
        const val FADE_IN_MS = 5.0

        /** La música baja a 0.55 (unos -5 dB) mientras habla la voz. */
        const val DUCK_LEVEL = 0.55
        const val DUCK_ATTACK_MS = 12.0
        const val DUCK_RELEASE_MS = 160.0
        private const val GAIN_SMOOTHING_MS = 25.0
        private const val JUMP_RELEASE_MS = 20.0
        private const val CHOKE_RELEASE_MS = 25.0
        private const val FINALE_GAIN = 1f

        /** Un golpe que llega tarde por menos de esto (ms reales) suena de inmediato; si no, se salta. */
        const val LATE_TOLERANCE_MS = 40.0

        /** Los tiempos de la sesión van en ms enteros redondeados hacia arriba: 1 ms de margen. */
        private const val EDGE_MS = 1.0
        private const val EPSILON = 1e-6

        /** Limitador suave: lineal hasta 0.8 y luego se curva sin pasar nunca de 1. */
        private const val KNEE = 0.8f

        fun limit(x: Float): Float {
            val magnitude = abs(x)
            if (magnitude <= KNEE) return x
            val shaped = KNEE + (1 - KNEE) * tanh((magnitude - KNEE) / (1 - KNEE))
            return if (x < 0) -shaped else shaped
        }

        /** El oído escucha en escala logarítmica: el deslizador se eleva al cuadrado. */
        fun perceptual(volume: Float): Double = volume.coerceIn(0f, 1f).toDouble().let { it * it }

        private fun ceilDiv(time: Double, unit: Double): Long = ceil(time / unit - EPSILON).toLong()
    }
}
