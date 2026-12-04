package com.disisot.app.domain.practice

/**
 * Convierte tiempo real en tiempo de lección (milisegundos del video a velocidad 1x), con
 * velocidad variable y pausa. La posición puede ser negativa: así se representa la entrada
 * "5, 6, 7, 8" antes del primer tiempo.
 */
class LessonClock {
    var speed: Float = 1f
        private set
    var isRunning: Boolean = false
        private set

    private var anchorRealMs = 0L
    private var anchorPositionMs = 0L

    fun start(nowMs: Long, fromPositionMs: Long) {
        anchorRealMs = nowMs
        anchorPositionMs = fromPositionMs
        isRunning = true
    }

    fun pause(nowMs: Long) {
        if (!isRunning) return
        anchorPositionMs = position(nowMs)
        anchorRealMs = nowMs
        isRunning = false
    }

    /** Cambia la velocidad sin saltos: la posición actual se conserva. */
    fun setSpeed(newSpeed: Float, nowMs: Long) {
        require(newSpeed > 0f) { "La velocidad debe ser positiva" }
        anchorPositionMs = position(nowMs)
        anchorRealMs = nowMs
        speed = newSpeed
    }

    fun position(nowMs: Long): Long =
        // Se trunca: la posición nunca se adelanta al tiempo real.
        if (isRunning) anchorPositionMs + ((nowMs - anchorRealMs) * speed.toDouble()).toLong() else anchorPositionMs
}
