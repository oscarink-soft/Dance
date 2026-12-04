package com.disisot.app.pose

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PoseModel
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * [PoseDetector] con MediaPipe Pose Landmarker en modo LIVE_STREAM, sin conexión.
 *
 * Intenta primero la GPU y, si el teléfono no la admite (o falla durante la ejecución), vuelve a
 * la CPU. Toda la gestión del modelo ocurre en un hilo propio; [detect] puede llamarse desde el
 * hilo de la cámara.
 */
class MediaPipePoseDetector(context: Context) : PoseDetector {

    private val appContext = context.applicationContext
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "dance-pose").apply { priority = Thread.NORM_PRIORITY + 1 }
    }

    /** Evita enviar un cuadro a un modelo que se está cerrando (detectAsync solo encola: es breve). */
    private val lock = Any()

    @Volatile private var listener: PoseDetector.Listener? = null
    @Volatile private var landmarker: PoseLandmarker? = null
    @Volatile private var closed = false

    // Solo se usan en el hilo [executor].
    private var currentModel: PoseModel? = null
    private var gpuFailed = false
    @Volatile private var generation = 0

    // Datos del cuadro en curso, para el resultado (LIVE_STREAM no devuelve la imagen original).
    @Volatile private var lastFrameWidth = 0
    @Volatile private var lastFrameHeight = 0
    @Volatile private var lastTimestampMs = -1L

    override fun setListener(listener: PoseDetector.Listener?) {
        this.listener = listener
    }

    override fun start(model: PoseModel, delegate: InferenceDelegate?) {
        runOnDetectorThread { load(model, delegate) }
    }

    override fun detect(frame: Bitmap, timestampMs: Long) {
        synchronized(lock) {
            val current = landmarker ?: return
            if (closed || timestampMs <= lastTimestampMs) return
            lastTimestampMs = timestampMs
            lastFrameWidth = frame.width
            lastFrameHeight = frame.height
            try {
                current.detectAsync(BitmapImageBuilder(frame).build(), timestampMs)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Cuadro descartado: ${e.message}")
            }
        }
    }

    override fun close() {
        closed = true
        listener = null
        executor.execute { closeLandmarker() }
        executor.shutdown()
    }

    private fun load(model: PoseModel, preferred: InferenceDelegate?) {
        if (closed) return
        closeLandmarker()
        currentModel = model
        val token = ++generation

        // Elegido a mano: ese primero y el otro de respaldo. Automático: GPU y luego CPU, salvo
        // que la GPU ya haya fallado en este teléfono.
        val delegates = when (preferred) {
            InferenceDelegate.GPU -> listOf(InferenceDelegate.GPU, InferenceDelegate.CPU)
            InferenceDelegate.CPU -> listOf(InferenceDelegate.CPU, InferenceDelegate.GPU)
            null -> if (gpuFailed) listOf(InferenceDelegate.CPU) else listOf(InferenceDelegate.GPU, InferenceDelegate.CPU)
        }
        var lastError: Throwable? = null
        for (delegate in delegates) {
            try {
                val created = create(model, delegate, token)
                synchronized(lock) {
                    landmarker = created
                    lastTimestampMs = -1L
                }
                Log.i(TAG, "Modelo ${model.label} listo en $delegate")
                listener?.onReady(model, delegate)
                return
            } catch (e: Throwable) {
                lastError = e
                if (delegate == InferenceDelegate.GPU) gpuFailed = true
                Log.w(TAG, "No se pudo cargar ${model.label} en $delegate: ${e.message}")
            }
        }
        listener?.onError(lastError ?: IllegalStateException("Sin acelerador disponible"))
    }

    /** Ignora el trabajo que llegue después de [close] (por ejemplo, un error tardío de la GPU). */
    private fun runOnDetectorThread(block: () -> Unit) {
        if (closed) return
        try {
            executor.execute(block)
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun closeLandmarker() {
        val previous = synchronized(lock) { landmarker.also { landmarker = null } }
        previous?.close()
    }

    private fun create(model: PoseModel, delegate: InferenceDelegate, token: Int): PoseLandmarker {
        val base = BaseOptions.builder()
            .setModelAssetPath(model.assetPath)
            .setDelegate(if (delegate == InferenceDelegate.GPU) Delegate.GPU else Delegate.CPU)
            .build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.5f)
            .setMinPosePresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setOutputSegmentationMasks(false)
            .setResultListener { result, _ -> if (token == generation) deliver(result) }
            .setErrorListener { error ->
                Log.e(TAG, "Error de MediaPipe en $delegate", error)
                if (delegate == InferenceDelegate.GPU) {
                    // Algunas GPU fallan al ejecutar aunque el modelo cargue: pasamos a CPU.
                    runOnDetectorThread {
                        if (token == generation) {
                            gpuFailed = true
                            currentModel?.let { load(it, InferenceDelegate.CPU) }
                        }
                    }
                }
            }
            .build()
        return PoseLandmarker.createFromOptions(appContext, options)
    }

    private fun deliver(result: PoseLandmarkerResult) {
        val target = listener ?: return
        val inferenceMs = SystemClock.uptimeMillis() - result.timestampMs()
        val people = result.landmarks()
        if (people.isEmpty() || people[0].size != LANDMARK_COUNT) {
            target.onResult(null)
            return
        }
        val landmarks = people[0].map { p ->
            Landmark(
                x = p.x(),
                y = p.y(),
                z = p.z(),
                visibility = p.visibility().orElse(1f),
            )
        }
        target.onResult(
            DetectedPose(
                landmarks = landmarks,
                imageWidth = lastFrameWidth,
                imageHeight = lastFrameHeight,
                timestampMs = result.timestampMs(),
                inferenceMs = inferenceMs,
            ),
        )
    }

    private companion object {
        const val TAG = "DancePose"
        const val LANDMARK_COUNT = 33
    }
}
