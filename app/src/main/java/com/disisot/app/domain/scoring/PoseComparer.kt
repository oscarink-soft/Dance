package com.disisot.app.domain.scoring

import com.disisot.app.domain.model.Instructor
import com.disisot.app.domain.practice.circularDifference
import kotlin.math.abs

/** Diferencias con el instructor en un instante, en grados (siempre positivas); NaN = sin medir. */
class Comparison(
    val differences: FloatArray,
    /** Desfase (ms de lección) con el que mejor coincidiste: negativo = ibas detrás. */
    val offsetMs: Long,
) {
    operator fun get(angle: BodyAngle): Float = differences[angle.ordinal]
}

/**
 * Compara la pose del usuario con la del instructor.
 *
 * Al seguir a alguien siempre se va un poco detrás (se ve, se entiende y luego se mueve). Por eso
 * no se compara solo contra el mismo instante: se busca el instante del instructor que mejor
 * coincide entre [maxLagMs] antes y [maxLeadMs] después (en tiempo real; se convierte a tiempo
 * de la lección según la velocidad) y se usan las diferencias de ese instante. Fuera de esa
 * ventana, ir tarde sí cuenta como error.
 */
class PoseComparer(
    private val frameTimesMs: LongArray,
    private val referenceAngles: Array<FloatArray>,
    private val loopMs: Long,
    private val maxLagMs: Long = 400L,
    private val maxLeadMs: Long = 150L,
) {
    init {
        require(frameTimesMs.size == referenceAngles.size && frameTimesMs.isNotEmpty())
    }

    /**
     * [user]: ángulos del usuario ([JointAngles.measure]). [lessonTimeMs]: tiempo de la lección
     * (dentro del ciclo) del cuadro de cámara. Devuelve null si no hay ningún ángulo comparable.
     */
    fun compare(user: FloatArray, lessonTimeMs: Long, speed: Float): Comparison? {
        val lag = (maxLagMs * speed).toLong()
        val lead = (maxLeadMs * speed).toLong()
        var bestIndex = -1
        var bestOffset = 0L
        var bestCost = Float.MAX_VALUE
        for (i in frameTimesMs.indices) {
            val offset = circularDifference(frameTimesMs[i], lessonTimeMs, loopMs)
            if (offset < -lag || offset > lead) continue
            val cost = meanDifference(user, referenceAngles[i]) ?: continue
            // Entre poses casi iguales (el instructor quieto), preferir la más cercana en el tiempo.
            val penalized = cost + abs(offset) * TIME_PENALTY_DEG_PER_MS
            if (penalized < bestCost) {
                bestCost = penalized
                bestIndex = i
                bestOffset = offset
            }
        }
        if (bestIndex < 0) return null
        val reference = referenceAngles[bestIndex]
        val differences = FloatArray(BodyAngle.COUNT) { a ->
            if (user[a].isNaN() || reference[a].isNaN()) Float.NaN else abs(wrapDegrees(user[a] - reference[a]))
        }
        return Comparison(differences, bestOffset)
    }

    private fun meanDifference(user: FloatArray, reference: FloatArray): Float? {
        var sum = 0f
        var count = 0
        for (a in user.indices) {
            if (user[a].isNaN() || reference[a].isNaN()) continue
            sum += abs(wrapDegrees(user[a] - reference[a]))
            count++
        }
        return if (count == 0) null else sum / count
    }

    companion object {
        /** 0.4 s de diferencia "cuestan" menos de 1°: solo desempata. */
        private const val TIME_PENALTY_DEG_PER_MS = 0.002f

        fun forInstructor(instructor: Instructor): PoseComparer {
            val width = instructor.video.width.toFloat()
            val height = instructor.video.height.toFloat()
            val frames = instructor.frames
            return PoseComparer(
                frameTimesMs = LongArray(frames.size) { frames[it].timeMs },
                referenceAngles = Array(frames.size) { JointAngles.measure(frames[it].landmarks, width, height) },
                loopMs = instructor.loopDurationMs,
            )
        }
    }
}
