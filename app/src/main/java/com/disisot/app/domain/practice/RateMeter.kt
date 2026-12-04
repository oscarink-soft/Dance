package com.disisot.app.domain.practice

/**
 * Frecuencia de un evento (cuadros por segundo) en una ventana móvil de [windowMs].
 * Seguro entre hilos: la cámara y MediaPipe marcan eventos desde sus propios hilos.
 */
class RateMeter(private val windowMs: Long = 2_000L) {
    private val times = ArrayDeque<Long>()
    private var firstMarkMs = -1L

    @Synchronized
    fun mark(nowMs: Long) {
        if (firstMarkMs < 0) firstMarkMs = nowMs
        times.addLast(nowMs)
        trim(nowMs)
    }

    /** Eventos por segundo. Durante el arranque usa el tiempo transcurrido desde el primer evento. */
    @Synchronized
    fun perSecond(nowMs: Long): Float {
        trim(nowMs)
        if (firstMarkMs < 0 || times.isEmpty()) return 0f
        val span = minOf(windowMs, nowMs - firstMarkMs)
        if (span <= 0L) return 0f
        return times.size * 1000f / span
    }

    @Synchronized
    fun reset() {
        times.clear()
        firstMarkMs = -1L
    }

    private fun trim(nowMs: Long) {
        while (times.isNotEmpty() && times.first() <= nowMs - windowMs) times.removeFirst()
    }
}

/** Promedio de las últimas [size] muestras (por ejemplo, milisegundos de inferencia). */
class RollingAverage(private val size: Int = 30) {
    private val samples = ArrayDeque<Long>()
    private var sum = 0L

    @Synchronized
    fun add(value: Long) {
        samples.addLast(value)
        sum += value
        if (samples.size > size) sum -= samples.removeFirst()
    }

    @Synchronized
    fun average(): Float = if (samples.isEmpty()) 0f else sum.toFloat() / samples.size

    @Synchronized
    fun reset() {
        samples.clear()
        sum = 0L
    }
}

/** Métricas que se muestran en el panel de rendimiento y se escriben en Logcat. */
data class PerformanceStats(
    /** Cuadros que entrega el sensor de la cámara (baja con poca luz). */
    val sensorFps: Float,
    /** Cuadros que llegan al análisis (menos que el sensor si preparar cada uno es lento). */
    val cameraFps: Float,
    /** Milisegundos para convertir un cuadro y enviarlo al detector. */
    val prepMs: Float,
    val imageWidth: Int,
    val imageHeight: Int,
    /** Poses por segundo que devuelve MediaPipe. */
    val poseFps: Float,
    /** Milisegundos desde que se toma el cuadro hasta que llega su pose. */
    val inferenceMs: Float,
    val model: PoseModel,
    val delegate: InferenceDelegate?,
    val autoFallback: Boolean,
) {
    /** Línea para Logcat (etiqueta DanceFps). */
    fun toLogLine(): String =
        "sensor=%.1f fps  analisis=%.1f fps  prep=%.0f ms  img=%dx%d  pose=%.1f fps  inferencia=%.0f ms  modelo=%s  %s%s".format(
            java.util.Locale.ROOT,
            sensorFps, cameraFps, prepMs, imageWidth, imageHeight, poseFps, inferenceMs, model.label, delegate?.name ?: "-",
            if (autoFallback) "  (cambio automatico a lite)" else "",
        )

    companion object {
        val EMPTY = PerformanceStats(0f, 0f, 0f, 0, 0, 0f, 0f, PoseModel.FULL, null, autoFallback = false)
    }
}

/**
 * Decide cuándo pasar del modelo full al lite: si las poses por segundo se quedan por debajo de
 * [minPoseFps] durante [sustainMs] seguidos (después de [warmUpMs] de arranque).
 */
class ModelFallbackPolicy(
    private val minPoseFps: Float = 15f,
    private val sustainMs: Long = 3_000L,
    private val warmUpMs: Long = 2_000L,
) {
    private var startMs = -1L
    private var slowSinceMs = -1L

    fun reset() {
        startMs = -1L
        slowSinceMs = -1L
    }

    /** true cuando hay que cambiar a lite. Llamar periódicamente mientras se usa el modelo full. */
    fun shouldFallBack(nowMs: Long, poseFps: Float): Boolean {
        if (startMs < 0) startMs = nowMs
        if (nowMs - startMs < warmUpMs) return false
        if (poseFps >= minPoseFps) {
            slowSinceMs = -1L
            return false
        }
        if (slowSinceMs < 0) slowSinceMs = nowMs
        return nowMs - slowSinceMs >= sustainMs
    }
}
