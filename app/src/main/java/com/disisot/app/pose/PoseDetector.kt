package com.disisot.app.pose

import android.graphics.Bitmap
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PoseModel

/**
 * Detecta la pose de una persona en cuadros de la cámara. Las respuestas llegan a [Listener] en
 * el hilo del detector, en el mismo orden en que se enviaron los cuadros.
 */
interface PoseDetector : AutoCloseable {

    interface Listener {
        /** Modelo listo para recibir cuadros. */
        fun onReady(model: PoseModel, delegate: InferenceDelegate)

        /** Resultado de un cuadro: [pose] es null si no hay nadie en la imagen. */
        fun onResult(pose: DetectedPose?)

        /** El modelo no se pudo cargar con ningún acelerador. */
        fun onError(error: Throwable)
    }

    fun setListener(listener: Listener?)

    /**
     * Carga (o cambia a) [model]. Mientras carga, los cuadros que lleguen se descartan.
     * [delegate] null prueba GPU y luego CPU; si se indica uno, se intenta primero ese.
     */
    fun start(model: PoseModel, delegate: InferenceDelegate? = null)

    /**
     * Envía un cuadro ya rotado a la orientación de la pantalla y sin espejar. [timestampMs] debe
     * crecer en cada llamada. El detector puede descartar cuadros si sigue ocupado con el anterior.
     */
    fun detect(frame: Bitmap, timestampMs: Long)

    override fun close()
}
