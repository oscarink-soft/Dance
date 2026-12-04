package com.disisot.app.domain.practice

/**
 * Detecta poca luz por la velocidad del sensor: con poca luz la cámara alarga la exposición y
 * entrega menos cuadros (en un Redmi Note 9: 10 fps con poca luz, 29 con buena luz). Se activa
 * tras [holdMs] por debajo de [enterBelowFps] y se quita tras [holdMs] por encima de
 * [exitAboveFps]; la diferencia entre ambos evita que el aviso parpadee.
 */
class LowLightCheck(
    private val enterBelowFps: Float = 20f,
    private val exitAboveFps: Float = 24f,
    private val holdMs: Long = 3_000L,
) {
    var lowLight: Boolean = false
        private set
    private var candidateSinceMs = -1L

    /** [sensorFps] ≤ 0 significa que no hay medición (cámara apagada o sin datos): no cambia nada. */
    fun update(sensorFps: Float, nowMs: Long): Boolean {
        if (sensorFps <= 0f) {
            candidateSinceMs = -1L
            return lowLight
        }
        val wantsChange = if (lowLight) sensorFps >= exitAboveFps else sensorFps < enterBelowFps
        if (!wantsChange) {
            candidateSinceMs = -1L
        } else {
            if (candidateSinceMs < 0) candidateSinceMs = nowMs
            if (nowMs - candidateSinceMs >= holdMs) {
                lowLight = !lowLight
                candidateSinceMs = -1L
            }
        }
        return lowLight
    }

    fun reset() {
        lowLight = false
        candidateSinceMs = -1L
    }
}
