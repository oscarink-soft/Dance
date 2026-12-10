package com.disisot.app.audio

import com.disisot.app.domain.rhythm.RhythmHit
import com.disisot.app.domain.rhythm.RhythmPattern
import com.disisot.app.domain.rhythm.RhythmSound
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Cuentas de "Sincronizar el sonido": la clave suena en cada tiempo y la persona toca la pantalla
 * (o el OK del control) cuando la oye. Si los toques llegan, en promedio, X ms después de cuando
 * la app cree que suena la clave, la salida va X ms atrasada.
 */
object LatencyCalibration {
    /** Tiempos por minuto de la clave al calibrar: lento, para que no se confunda un tiempo con otro. */
    const val BPM = 75
    const val PERIOD_MS = 60_000.0 / BPM
    const val TAPS = 16

    /** Lo que suena: la clave sola en cada tiempo. */
    val PATTERN = RhythmPattern(
        name = "calibration",
        beats = 1,
        slotsPerBeat = 1,
        hits = listOf(RhythmHit(0, RhythmSound.CLAVE, 1f)),
        finale = emptyList(),
    )

    /** Por debajo de esto (ms), la salida se considera a tiempo. */
    const val ON_TIME_MS = 15

    /** Ventana de cada tiempo: un toque se atribuye al tiempo que cayó entre 200 ms después y 600 ms antes. */
    private const val EARLY_MS = 200.0
    private const val MIN_KEPT = 10
    private const val MAX_SPREAD_MS = 60.0
    private const val MIN_OUTLIER_MS = 40.0

    sealed interface Result {
        /** [offsetMs]: cuánto más hay que compensar (se suma a lo que ya se compensaba). */
        data class Measured(val offsetMs: Int, val spreadMs: Int, val used: Int) : Result

        /** Los toques no fueron parejos: hay que repetir. */
        data class Uneven(val spreadMs: Int, val used: Int) : Result
    }

    /**
     * [tapsMs]: instantes de los toques; [firstBeatMs]: instante en que (según la app) se oye la
     * primera clave; las siguientes, cada [periodMs]. Todo en el mismo reloj (uptime).
     *
     * Descarta los toques que se apartan mucho de la mediana (un toque doble, una distracción) y
     * promedia el resto. Si quedan menos de 10 o están muy dispersos, pide repetir.
     */
    fun analyze(tapsMs: List<Long>, firstBeatMs: Double, periodMs: Double = PERIOD_MS): Result {
        val deltas = tapsMs.map { tap ->
            val relative = tap - firstBeatMs
            // Desfase dentro de la ventana [-200, periodo - 200): el tiempo más cercano "hacia atrás".
            Math.floorMod((relative + EARLY_MS).roundToLong(), periodMs.roundToLong()) - EARLY_MS
        }
        if (deltas.isEmpty()) return Result.Uneven(0, 0)
        val median = median(deltas)
        val mad = median(deltas.map { abs(it - median) }) * 1.4826
        val limit = maxOf(3 * mad, MIN_OUTLIER_MS)
        val kept = deltas.filter { abs(it - median) <= limit }
        val mean = kept.average()
        val spread = sqrt(kept.sumOf { (it - mean) * (it - mean) } / kept.size)
        return if (kept.size < MIN_KEPT || spread > MAX_SPREAD_MS) {
            Result.Uneven(spread.roundToInt(), kept.size)
        } else {
            Result.Measured(mean.roundToInt(), spread.roundToInt(), kept.size)
        }
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
    }

    private fun Double.roundToLong(): Long = Math.round(this)
}
