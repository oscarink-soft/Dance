package com.disisot.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.LifecycleOwner
import android.util.Size
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Cuadro de la cámara listo para analizar: derecho según la pantalla y sin espejar. */
fun interface FrameConsumer {
    fun onFrame(frame: Bitmap, timestampMs: Long)
}

/**
 * Cámara frontal con dos usos: la vista previa (que CameraX ya muestra espejada) y el análisis de
 * cuadros para MediaPipe. Ambos piden proporción 16:9 para que vean el mismo campo visual y el
 * esqueleto coincida con la imagen.
 */
class FrontCamera(context: Context) {

    private val appContext = context.applicationContext
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "dance-camera") }

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    /** Superficie para [androidx.camera.compose.CameraXViewfinder]. */
    val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    /** true si se usa la cámara frontal (la imagen se muestra espejada). */
    var isFront: Boolean = true
        private set

    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null

    /**
     * Abre la cámara ligada al ciclo de vida de [owner]. Usa la frontal; si el dispositivo no
     * tiene, la trasera. Lanza [NoCameraException] si no hay ninguna.
     */
    suspend fun bind(owner: LifecycleOwner, displayRotation: Int, consumer: FrameConsumer) {
        val cameraProvider = ProcessCameraProvider.awaitInstance(appContext)
        provider = cameraProvider

        val selector = when {
            cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
            cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
            else -> throw NoCameraException()
        }
        isFront = selector == CameraSelector.DEFAULT_FRONT_CAMERA

        val sixteenByNine = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            .build()
        val newPreview = Preview.Builder()
            .setResolutionSelector(sixteenByNine)
            .setTargetRotation(displayRotation)
            .build()
            .also { it.setSurfaceProvider { request -> _surfaceRequest.value = request } }

        // 640×360 basta para el esqueleto y mantiene la inferencia rápida.
        val analysisSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(ANALYSIS_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
            )
            .build()
        val newAnalysis = ImageAnalysis.Builder()
            .setResolutionSelector(analysisSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setOutputImageRotationEnabled(true)
            .setTargetRotation(displayRotation)
            .build()
            .also { it.setAnalyzer(analysisExecutor) { image -> analyze(image, consumer) } }

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(owner, selector, newPreview, newAnalysis)
        preview = newPreview
        analysis = newAnalysis
    }

    /** Actualiza la orientación cuando gira la pantalla (también en giros de 180°). */
    fun setDisplayRotation(rotation: Int) {
        preview?.targetRotation = rotation
        analysis?.targetRotation = rotation
    }

    fun unbind() {
        analysis?.clearAnalyzer()
        provider?.unbindAll()
        preview = null
        analysis = null
        _surfaceRequest.value = null
    }

    fun shutdown() {
        unbind()
        analysisExecutor.shutdown()
    }

    private fun analyze(image: ImageProxy, consumer: FrameConsumer) {
        image.use {
            val timestampMs = SystemClock.uptimeMillis()
            val bitmap = it.toBitmap()
            // Con la rotación activada CameraX ya entrega la imagen derecha (0°); por si un
            // dispositivo no lo respeta, se rota aquí.
            val rotation = it.imageInfo.rotationDegrees
            val upright = if (rotation == 0) bitmap else bitmap.rotated(rotation)
            consumer.onFrame(upright, timestampMs)
        }
    }

    private fun Bitmap.rotated(degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    }

    private companion object {
        val ANALYSIS_SIZE = Size(640, 360)
    }
}

class NoCameraException : Exception("El dispositivo no tiene cámara")
