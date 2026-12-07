package com.disisot.app.audio

import com.disisot.app.domain.practice.SoundTimeline
import com.disisot.app.domain.rhythm.RhythmSound

/** Un golpe disparado por el mezclador. [tag]: el sonido, o el número de la cuenta. */
data class Trigger(val kind: TriggerKind, val tag: Any, val frame: Long)

/**
 * El hilo de audio sin Android: pide al mezclador bloques de [block] cuadros, cada uno con la
 * línea de tiempo vigente cuando se escribe. [renderAheadMs]: cuánto antes de sonar se escribe
 * cada bloque (lo que hay en el búfer de salida). El cuadro f suena en f / sampleRate s.
 */
class OfflineRender(
    val mixer: PracticeMixer,
    val sampleRate: Int,
    private val block: Int = 240,
    private val renderAheadMs: Double = 0.0,
) {
    val triggers = mutableListOf<Trigger>()

    init {
        mixer.onTrigger = TriggerListener { kind, tag, frame -> triggers += Trigger(kind, tag, frame) }
    }

    fun msOf(frame: Long): Double = frame * 1_000.0 / sampleRate

    /** Mezcla [seconds] s y devuelve el estéreo intercalado. */
    fun render(
        seconds: Double,
        settings: (realMs: Double) -> MixSettings = { MixSettings() },
        timeline: (realMs: Double) -> SoundTimeline,
    ): FloatArray {
        val frames = (seconds * sampleRate).toInt()
        val out = FloatArray(frames * 2)
        val buffer = FloatArray(block * 2)
        var frame = 0
        while (frame < frames) {
            val count = minOf(block, frames - frame)
            val presentMs = msOf(frame.toLong())
            val writtenAt = presentMs - renderAheadMs
            mixer.render(buffer, count, timeline(writtenAt), presentMs, settings(writtenAt))
            System.arraycopy(buffer, 0, out, frame * 2, count * 2)
            frame += count
        }
        return out
    }

    fun hits(sound: RhythmSound): List<Long> = triggers.filter { it.kind == TriggerKind.HIT && it.tag == sound }.map { it.frame }

    fun counts(): List<Pair<Int, Long>> = triggers.filter { it.kind == TriggerKind.COUNT }.map { (it.tag as Int) to it.frame }
}

/** Canal izquierdo de un estéreo intercalado. */
fun FloatArray.left(): FloatArray = FloatArray(size / 2) { this[it * 2] }
