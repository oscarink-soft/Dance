package com.disisot.app.domain.practice

/**
 * Convierte tiempo real en tiempo de lección (milisegundos del video a velocidad 1x), con
 * velocidad variable y pausa. La posición puede ser negativa: así se representa la entrada
 * "5, 6, 7, 8" antes del primer tiempo.
 *
 * El reloj puede arrancar un poco en el futuro ([start] con un instante posterior a "ahora"):
 * hasta entonces la posición se queda quieta. Así el audio, que se calcula por adelantado, alcanza
 * a tocar el primer golpe de la entrada.
 */
class LessonClock {
    var speed: Float = 1f
        private set
    var isRunning: Boolean = false
        private set

    /** Instante real desde el que corre la posición [anchorPositionMs] (puede estar en el futuro). */
    var anchorRealMs = 0L
        private set
    var anchorPositionMs = 0L
        private set

    fun start(atMs: Long, fromPositionMs: Long) {
        anchorRealMs = atMs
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
        if (!isRunning || nowMs >= anchorRealMs) {
            anchorPositionMs = position(nowMs)
            anchorRealMs = nowMs
        }
        speed = newSpeed
    }

    fun position(nowMs: Long): Long = when {
        !isRunning || nowMs <= anchorRealMs -> anchorPositionMs
        // Se trunca: la posición nunca se adelanta al tiempo real.
        else -> anchorPositionMs + ((nowMs - anchorRealMs) * speed.toDouble()).toLong()
    }
}
