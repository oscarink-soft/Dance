package com.disisot.app.domain.model

import com.disisot.app.domain.floor.FloorPlan
import com.disisot.app.domain.rhythm.LessonRhythm
import com.disisot.app.domain.song.LessonSong
import java.util.Locale

/** Texto con traducciones por idioma ("es", "en", …). */
data class LocalizedText(val values: Map<String, String>) {

    /** Devuelve el texto en el idioma pedido, luego en español y, si no, el primero disponible. */
    fun resolve(locale: Locale = Locale.getDefault()): String =
        values[locale.toLanguageTag()]
            ?: values[locale.language]
            ?: values[FALLBACK_LANGUAGE]
            ?: values.values.firstOrNull()
            .orEmpty()

    companion object {
        const val FALLBACK_LANGUAGE = "es"
        fun of(spanish: String) = LocalizedText(mapOf(FALLBACK_LANGUAGE to spanish))
    }
}

enum class LessonLevel { BEGINNER, INTERMEDIATE, ADVANCED }

data class LessonVideo(
    /** Ruta del video dentro de la carpeta de la lección. */
    val file: String,
    val width: Int,
    val height: Int,
    /** true si el video ya viene espejado (las coordenadas de las poses nunca lo están). */
    val mirrored: Boolean,
) {
    val aspectRatio: Float get() = width.toFloat() / height.toFloat()
}

/** Datos de una lección necesarios para la lista (sin la secuencia de poses). */
data class LessonSummary(
    val id: String,
    val order: Int,
    val style: String,
    val level: LessonLevel,
    val title: LocalizedText,
    val description: LocalizedText,
    val bpm: Int,
    val countsPerCycle: Int,
    /** Tiempos de la cuenta en los que se da un paso (los demás son pausas). */
    val stepCounts: Set<Int>,
) {
    val beatMs: Double get() = 60_000.0 / bpm
    val cycleDurationMs: Long get() = (beatMs * countsPerCycle).toLong()
}

/**
 * Lección completa: metadatos, pasos, ritmo y, si la trae, la referencia del instructor (video y
 * poses) y la canción de YouTube con su tiempo marcado.
 *
 * Sin [instructor] la lección es de "solo pasos" (las coreografías de la comunidad): no hay
 * silueta ni puntaje; se practica con la vista superior ([floor], obligatorio en ese caso).
 */
data class Lesson(
    val summary: LessonSummary,
    val folder: String,
    val firstCountMs: Long,
    val instructor: Instructor?,
    /** Pasos vistos desde arriba; null si la lección no los trae. */
    val floor: FloorPlan? = null,
    /** Ritmo que toca la app mientras practicas. */
    val rhythm: LessonRhythm = LessonRhythm.defaultFor(summary.style),
    /** Canción de YouTube sobre la que se marcaron los pasos; null si no hay. */
    val song: LessonSong? = null,
) {
    val id: String get() = summary.id

    /** Duración de una vuelta: la del video del instructor o, sin él, un ciclo de la cuenta. */
    val loopDurationMs: Long get() = instructor?.loopDurationMs ?: summary.cycleDurationMs

    /** Tiempo de la cuenta (1..countsPerCycle) que suena en [timeMs], contando desde [firstCountMs]. */
    fun countAt(timeMs: Long): Int = summary.countAt(timeMs - firstCountMs)
}

/** Referencia del instructor: el video y la secuencia de poses extraída de él. */
data class Instructor(
    val video: LessonVideo,
    val sourceKind: String,
    val fps: Int,
    /** Al menos un cuadro, con tiempos crecientes. */
    val frames: List<PoseFrame>,
) {
    init {
        require(frames.isNotEmpty()) { "el instructor necesita al menos un cuadro" }
    }

    val durationMs: Long get() = frames.last().timeMs

    /** Duración de una vuelta: del primer cuadro hasta que se repite (último cuadro + un intervalo). */
    val loopDurationMs: Long get() = durationMs + frameIntervalMs

    /** Pose más cercana (anterior o igual) al tiempo dado; ciclo en bucle. */
    fun frameAt(timeMs: Long): PoseFrame {
        val loop = loopDurationMs
        val t = Math.floorMod(timeMs, loop)
        var low = 0
        var high = frames.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (frames[mid].timeMs <= t) low = mid else high = mid - 1
        }
        return frames[low]
    }

    /** Separación entre los dos últimos cuadros: cierra el bucle sin saltos. */
    private val frameIntervalMs: Long
        get() = if (frames.size > 1) {
            frames[frames.lastIndex].timeMs - frames[frames.lastIndex - 1].timeMs
        } else {
            if (fps > 0) 1000L / fps else 33L
        }
}

/** Tiempo de la cuenta (1..countsPerCycle) para un instante medido desde el primer tiempo. */
fun LessonSummary.countAt(elapsedMs: Long): Int {
    val beat = Math.floorDiv((elapsedMs * bpm), 60_000L)
    return Math.floorMod(beat, countsPerCycle.toLong()).toInt() + 1
}
