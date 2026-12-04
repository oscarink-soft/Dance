package com.disisot.app.domain.practice

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Qué hacer con el reproductor del video de referencia en este cuadro. */
data class VideoCommand(
    val play: Boolean,
    /** Velocidad a usar: la de la práctica, con una corrección pequeña si el video se desfasa. */
    val speed: Float,
    /** Posición a la que saltar, o null para no tocarla. */
    val seekToMs: Long?,
)

/**
 * Mantiene el video del instructor alineado con el reloj de la sesión (el que manda la cuenta y
 * la silueta).
 *
 * Saltar a una posición obliga a decodificar desde el cuadro clave anterior, lo que en un
 * teléfono de gama media tarda 100–300 ms; si se saltara por cada desfase pequeño, el video se
 * entrecortaría. Por eso:
 * - Desfase pequeño mientras se baila: se acelera o frena el video hasta ±[maxCorrection]
 *   (imperceptible) hasta alcanzar el reloj.
 * - Desfase grande ([seekThresholdMs]) o video quieto: se salta, como mucho una vez cada
 *   [seekCooldownMs].
 */
class VideoSync(
    private val seekThresholdMs: Long = 300L,
    private val pausedToleranceMs: Long = 40L,
    private val deadZoneMs: Long = 25L,
    /** Desfase que se corrige en un segundo, en ms. */
    private val correctionWindowMs: Float = 1_000f,
    private val maxCorrection: Float = 0.1f,
    private val seekCooldownMs: Long = 500L,
) {
    private var lastSeekMs = Long.MIN_VALUE / 2

    /**
     * [targetMs]: tiempo de la lección que debería verse. [positionMs] y [durationMs]: del
     * reproductor ([durationMs] ≤ 0 si aún no se conoce).
     */
    fun decide(
        phase: SessionPhase,
        targetMs: Long,
        speed: Float,
        positionMs: Long,
        durationMs: Long,
        nowMs: Long,
    ): VideoCommand {
        val playing = phase == SessionPhase.DANCING
        val target = if (durationMs > 0) Math.floorMod(targetMs, durationMs) else targetMs
        val drift = if (durationMs > 0) circularDifference(target, positionMs, durationMs) else target - positionMs
        val tolerance = if (playing) seekThresholdMs else pausedToleranceMs
        if (abs(drift) > tolerance && nowMs - lastSeekMs >= seekCooldownMs) {
            lastSeekMs = nowMs
            return VideoCommand(playing, speed, seekToMs = target)
        }
        if (!playing || abs(drift) <= deadZoneMs) return VideoCommand(playing, speed, seekToMs = null)
        // Corrección en pasos de 2 %: evita cambiar la velocidad del reproductor en cada cuadro.
        val raw = (abs(drift) / correctionWindowMs).coerceAtMost(maxCorrection)
        val stepped = (raw / CORRECTION_STEP).roundToInt() * CORRECTION_STEP
        return VideoCommand(playing, speed * (1f + sign(drift.toFloat()) * stepped), seekToMs = null)
    }

    private companion object {
        const val CORRECTION_STEP = 0.02f
    }
}

/** a − b en un ciclo de largo [period], en el rango (−period/2, period/2]. */
internal fun circularDifference(a: Long, b: Long, period: Long): Long {
    val d = Math.floorMod(a - b, period)
    return if (d > period / 2) d - period else d
}
