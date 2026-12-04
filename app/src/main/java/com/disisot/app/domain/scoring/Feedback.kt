package com.disisot.app.domain.scoring

import com.disisot.app.domain.model.Bone
import kotlin.math.exp

/** Qué tan parecido está un segmento al del instructor. */
enum class Match { GOOD, CLOSE, OFF, UNKNOWN }

/** Estado de cada [BodyAngle] en un instante; se compara por valor para no redibujar de más. */
data class SegmentMatches(val values: List<Match>) {
    operator fun get(angle: BodyAngle): Match = values[angle.ordinal]

    /** Color de un hueso del esqueleto; UNKNOWN si no se compara (o no se vio). */
    fun forBone(bone: Bone): Match = BodyAngle.forBone(bone)?.let { get(it) } ?: Match.UNKNOWN
}

/**
 * Convierte las diferencias en colores estables. La diferencia de cada ángulo se suaviza
 * (constante de tiempo [timeConstantMs]) para que un error de detección de un solo cuadro no
 * haga parpadear el color; un ángulo que deja de verse más de [forgetAfterMs] vuelve a UNKNOWN.
 *
 * Umbrales: hasta [goodDegrees] verde, hasta [closeDegrees] amarillo, más allá rosa.
 */
class FeedbackSmoother(
    private val timeConstantMs: Float = 150f,
    private val goodDegrees: Float = 20f,
    private val closeDegrees: Float = 40f,
    private val forgetAfterMs: Long = 500L,
) {
    private val smoothed = FloatArray(BodyAngle.COUNT) { Float.NaN }
    private val lastSeenMs = LongArray(BodyAngle.COUNT) { -1L }

    fun update(comparison: Comparison, nowMs: Long) {
        for (a in 0 until BodyAngle.COUNT) {
            val difference = comparison.differences[a]
            if (difference.isNaN()) continue
            val previous = smoothed[a]
            smoothed[a] = if (previous.isNaN() || lastSeenMs[a] < 0 || nowMs - lastSeenMs[a] > forgetAfterMs) {
                difference
            } else {
                val alpha = 1f - exp(-(nowMs - lastSeenMs[a]).coerceAtLeast(0L) / timeConstantMs)
                previous + (difference - previous) * alpha
            }
            lastSeenMs[a] = nowMs
        }
    }

    fun matches(nowMs: Long): SegmentMatches = SegmentMatches(
        List(BodyAngle.COUNT) { a ->
            val value = smoothed[a]
            when {
                value.isNaN() || lastSeenMs[a] < 0 || nowMs - lastSeenMs[a] > forgetAfterMs -> Match.UNKNOWN
                value <= goodDegrees -> Match.GOOD
                value <= closeDegrees -> Match.CLOSE
                else -> Match.OFF
            }
        },
    )

    fun reset() {
        smoothed.fill(Float.NaN)
        lastSeenMs.fill(-1L)
    }
}
