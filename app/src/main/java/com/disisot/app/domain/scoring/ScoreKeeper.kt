package com.disisot.app.domain.scoring

import kotlin.math.abs
import kotlin.math.roundToInt

/** Puntaje de 0 a 100. Un grupo es null si casi nunca se pudo medir (p. ej. brazos tapados). */
data class PracticeScore(
    val overall: Int,
    val posture: Int?,
    val arms: Int?,
) {
    /** El grupo con más margen de mejora, si la diferencia es clara; null si van parejos. */
    val weakest: AngleGroup?
        get() {
            if (posture == null || arms == null || abs(posture - arms) < CLEAR_GAP) return null
            return if (posture < arms) AngleGroup.POSTURE else AngleGroup.ARMS
        }

    private companion object {
        const val CLEAR_GAP = 5
    }
}

/**
 * Junta las comparaciones de toda la práctica. Cada ángulo vale 1 hasta [fullCreditDegrees] de
 * diferencia y baja en línea recta hasta 0 en [zeroCreditDegrees]: un error pequeño casi no
 * resta y uno grande no resta más que "nada". Cada grupo es el promedio de sus ángulos en todas
 * las muestras; el total es el promedio de los grupos (postura y brazos pesan igual).
 */
class ScoreKeeper(
    private val fullCreditDegrees: Float = 15f,
    private val zeroCreditDegrees: Float = 60f,
    /** Muestras mínimas (≈ 1 s de baile) para dar un puntaje. */
    private val minSamples: Int = 20,
) {
    private val sums = DoubleArray(AngleGroup.entries.size)
    private val counts = IntArray(AngleGroup.entries.size)

    fun add(comparison: Comparison) {
        for (group in AngleGroup.entries) {
            var sum = 0f
            var count = 0
            for (angle in BodyAngle.entries) {
                if (angle.group != group) continue
                val difference = comparison[angle]
                if (difference.isNaN()) continue
                sum += similarity(difference)
                count++
            }
            if (count > 0) {
                sums[group.ordinal] += (sum / count).toDouble()
                counts[group.ordinal]++
            }
        }
    }

    fun score(): PracticeScore? {
        fun group(g: AngleGroup): Int? =
            if (counts[g.ordinal] < minSamples) null else (sums[g.ordinal] / counts[g.ordinal] * 100).roundToInt()
        val posture = group(AngleGroup.POSTURE)
        val arms = group(AngleGroup.ARMS)
        val groups = listOfNotNull(posture, arms)
        if (groups.isEmpty()) return null
        return PracticeScore(overall = groups.average().roundToInt(), posture = posture, arms = arms)
    }

    fun reset() {
        sums.fill(0.0)
        counts.fill(0)
    }

    /** 1 si la diferencia es pequeña, 0 si es grande, en línea recta entre ambas. */
    fun similarity(differenceDegrees: Float): Float =
        ((zeroCreditDegrees - differenceDegrees) / (zeroCreditDegrees - fullCreditDegrees)).coerceIn(0f, 1f)
}
