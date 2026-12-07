package com.disisot.app.audio

import kotlin.math.abs

/**
 * Cuándo se oye cada muestra que se escribe en la salida de audio.
 *
 * El sistema da de vez en cuando una marca: "la muestra N salió por la bocina en el instante T"
 * ([android.media.AudioTrack.getTimestamp]). Con eso se sabe la latencia de la salida sin
 * adivinarla. Pero el reloj de la tarjeta de sonido no avanza exactamente igual que el del
 * teléfono (difieren unas decenas de partes por millón: unos ms por minuto), así que la relación
 * se ajusta con una recta sobre las marcas recientes (las de unos 30 s). Esa recta corrige la deriva poco a poco y
 * sin saltos.
 *
 * Una marca suelta que no encaja (> [JUMP_NS]) se ignora; dos seguidas que coinciden entre sí
 * indican que la salida cambió de verdad (se conectó una bocina Bluetooth) y se empieza de nuevo.
 */
class OutputClock(private val sampleRate: Int) {
    private val nominalNsPerFrame = 1e9 / sampleRate
    private val frames = LongArray(WINDOW)
    private val times = LongArray(WINDOW)
    private var count = 0
    private var next = 0

    private var pendingFrame = 0L
    private var pendingTime = 0L
    private var hasPending = false

    // Recta vigente: tiempo = baseTime + (frame - baseFrame) * slope
    private var baseFrame = 0L
    private var baseTime = 0.0
    private var slope = nominalNsPerFrame

    val isReady: Boolean get() = count > 0

    /** Cuánto más rápido (positivo) o lento va el reloj de la salida que el del teléfono, en partes por millón. */
    val driftPpm: Double get() = (nominalNsPerFrame / slope - 1) * 1e6

    fun reset() {
        count = 0
        next = 0
        hasPending = false
        slope = nominalNsPerFrame
    }

    /** Registra una marca: la muestra [framePosition] se oyó en [nanoTime] (reloj monotónico). */
    fun onTimestamp(framePosition: Long, nanoTime: Long) {
        if (count > 0) {
            val error = nanoTime - presentationNs(framePosition)
            if (abs(error) > JUMP_NS) {
                // ¿Es la segunda marca que dice lo mismo? Entonces la salida cambió.
                if (hasPending && abs(predictFrom(pendingFrame, pendingTime, framePosition) - nanoTime) <= JUMP_NS) {
                    reset()
                    add(pendingFrame, pendingTime)
                    add(framePosition, nanoTime)
                } else {
                    pendingFrame = framePosition
                    pendingTime = nanoTime
                    hasPending = true
                }
                return
            }
        }
        hasPending = false
        add(framePosition, nanoTime)
    }

    /** Instante (ns) en el que se oirá la muestra [frame]. Requiere [isReady]. */
    fun presentationNs(frame: Long): Double = baseTime + (frame - baseFrame) * slope

    private fun predictFrom(frame: Long, time: Long, target: Long): Double = time + (target - frame) * nominalNsPerFrame

    private fun add(frame: Long, time: Long) {
        frames[next] = frame
        times[next] = time
        next = (next + 1) % WINDOW
        if (count < WINDOW) count++
        fit()
    }

    /** Recta por mínimos cuadrados; la pendiente solo se usa si las marcas cubren al menos 2 s. */
    private fun fit() {
        val newest = (next - 1 + WINDOW) % WINDOW
        val referenceFrame = frames[newest]
        val referenceTime = times[newest]
        var sumX = 0.0
        var sumY = 0.0
        var minX = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        for (i in 0 until count) {
            val x = (frames[i] - referenceFrame).toDouble()
            val y = (times[i] - referenceTime).toDouble()
            sumX += x
            sumY += y
            minX = minOf(minX, x)
            maxX = maxOf(maxX, x)
        }
        val meanX = sumX / count
        val meanY = sumY / count
        var newSlope = nominalNsPerFrame
        if (count >= 3 && (maxX - minX) >= MIN_SPAN_S * sampleRate) {
            var sxy = 0.0
            var sxx = 0.0
            for (i in 0 until count) {
                val dx = (frames[i] - referenceFrame) - meanX
                val dy = (times[i] - referenceTime) - meanY
                sxy += dx * dy
                sxx += dx * dx
            }
            val fitted = sxy / sxx
            // Más de 0.1 % de diferencia no es deriva: es una marca mala. Se queda lo nominal.
            if (abs(fitted / nominalNsPerFrame - 1) <= MAX_DRIFT) newSlope = fitted
        }
        slope = newSlope
        baseFrame = referenceFrame
        baseTime = referenceTime + meanY - meanX * newSlope
    }

    private companion object {
        const val WINDOW = 64
        const val JUMP_NS = 15_000_000L
        const val MIN_SPAN_S = 2.0
        const val MAX_DRIFT = 0.001
    }
}

/**
 * Lo que la persona compensa a mano para cada salida de audio (la bocina del teléfono, unos
 * audífonos Bluetooth, la TV por HDMI…): el sistema no siempre informa toda la latencia, sobre
 * todo por Bluetooth. Se mide en la pantalla "Sincronizar el sonido".
 */
object LatencyOffsets {
    const val MIN_MS = -200
    const val MAX_MS = 500
    const val STEP_MS = 10

    /** Clave estable de una salida: su tipo y su nombre. */
    fun key(type: Int, name: String): String = "$type:${name.trim()}"

    fun clamp(ms: Int): Int = ms.coerceIn(MIN_MS, MAX_MS)
}
