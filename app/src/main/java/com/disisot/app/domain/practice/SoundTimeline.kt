package com.disisot.app.domain.practice

/**
 * Lo que el audio necesita saber de la sesión para tocar a tiempo: el mismo reloj que mueve la
 * cuenta, la silueta y la vista superior. El hilo de audio lo lee y calcula qué tiempo de la
 * lección corresponde a cada muestra que va a sonar.
 *
 * Todos los tiempos de lección son ms desde el primer 1 (negativos en la entrada); los reales,
 * en el reloj de [android.os.SystemClock.uptimeMillis].
 */
data class SoundTimeline(
    /** Cambia cada vez que el reloj salta (empieza una entrada): el audio vuelve a ubicarse. */
    val generation: Int = 0,
    val running: Boolean = false,
    val anchorRealMs: Long = 0L,
    val anchorElapsedMs: Long = 0L,
    val speed: Float = 1f,
    /** Desde dónde suena la música: el inicio de la entrada. */
    val musicFromMs: Long = 0L,
    /** Desde dónde se dice la cuenta: los últimos 4 tiempos de la entrada ("5, 6, 7, 8"). */
    val voiceFromMs: Long = 0L,
    /** El último 1, si la práctica termina (sin bucle); null si sigue. */
    val endMs: Long? = null,
    /** La práctica terminó: la música se apaga más despacio, dejando sonar el golpe final. */
    val finished: Boolean = false,
) {
    /**
     * Tiempo de lección en el instante real [realMs]. A diferencia de la pantalla, antes del ancla
     * no se detiene: el audio se calcula por adelantado y una entrada puede arrancar un poco en el
     * futuro (para que el primer golpe no se pierda).
     */
    fun elapsedAt(realMs: Double): Double =
        if (running) anchorElapsedMs + (realMs - anchorRealMs) * speed else anchorElapsedMs.toDouble()

    companion object {
        val SILENT = SoundTimeline()
    }
}
