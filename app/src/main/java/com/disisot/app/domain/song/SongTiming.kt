package com.disisot.app.domain.song

import kotlin.math.floor

/** Desde [fromMs] (tiempo del video de YouTube) la canción va a [bpm]. */
data class TempoChange(val fromMs: Long, val bpm: Double)

/**
 * El tiempo marcado sobre una canción: el primer "1" cae en [firstOneMs] (ms desde el inicio del
 * video de YouTube) y de ahí los tiempos avanzan a [bpm]. Cada cambio de [segments] cambia el
 * tempo desde su momento sin mover el tiempo que suena en ese instante.
 *
 * Es la misma cuenta que hace el sitio (web/src/lib/choreography/timing.ts); las dos se prueban
 * con los mismos casos: docs/fixtures/coreografia/tiempos.json.
 */
data class SongTiming(
    val bpm: Double,
    val firstOneMs: Long,
    /** Ordenados por [TempoChange.fromMs], todos después de [firstOneMs]. */
    val segments: List<TempoChange> = emptyList(),
) {
    /** Tiempos transcurridos desde el primer "1" en [songMs]; negativo antes de él. */
    fun beatAt(songMs: Double): Double {
        var beat = 0.0
        var fromMs = firstOneMs.toDouble()
        var currentBpm = bpm
        for (change in segments) {
            if (songMs < change.fromMs) break
            beat += (change.fromMs - fromMs) * currentBpm / MS_PER_MINUTE
            fromMs = change.fromMs.toDouble()
            currentBpm = change.bpm
        }
        return beat + (songMs - fromMs) * currentBpm / MS_PER_MINUTE
    }

    /** Instante de la canción (ms) en el que cae el tiempo [beat]. Inverso de [beatAt]. */
    fun timeOfBeat(beat: Double): Double {
        var startBeat = 0.0
        var fromMs = firstOneMs.toDouble()
        var currentBpm = bpm
        for (change in segments) {
            val changeBeat = startBeat + (change.fromMs - fromMs) * currentBpm / MS_PER_MINUTE
            if (beat < changeBeat) break
            startBeat = changeBeat
            fromMs = change.fromMs.toDouble()
            currentBpm = change.bpm
        }
        return fromMs + (beat - startBeat) * MS_PER_MINUTE / currentBpm
    }

    /** Tiempo de la cuenta (1..[countsPerCycle]) que suena en [songMs]; antes del primer "1", el 8. */
    fun countAt(songMs: Double, countsPerCycle: Int): Int {
        // El margen evita que un redondeo deje el instante exacto de un tiempo en el anterior.
        val beat = floor(beatAt(songMs) + EDGE_BEATS).toLong()
        return Math.floorMod(beat, countsPerCycle.toLong()).toInt() + 1
    }

    /** Tempo que suena en [songMs]. */
    fun bpmAt(songMs: Double): Double = segments.lastOrNull { songMs >= it.fromMs }?.bpm ?: bpm

    companion object {
        private const val MS_PER_MINUTE = 60_000.0
        private const val EDGE_BEATS = 1e-6
    }
}

/**
 * Canción de YouTube de una coreografía: el video ([youtubeId]), el tramo que se baila
 * ([startMs]..[endMs], en ms del video) y el tiempo marcado.
 */
data class LessonSong(
    val youtubeId: String,
    val startMs: Long,
    val endMs: Long,
    val timing: SongTiming,
)
