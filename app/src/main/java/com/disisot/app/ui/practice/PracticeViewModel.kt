package com.disisot.app.ui.practice

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.camera.CameraListener
import com.disisot.app.domain.model.LocalizedText
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingCheck
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.ModelFallbackPolicy
import com.disisot.app.domain.practice.NormalizedRect
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.domain.practice.RateMeter
import com.disisot.app.domain.practice.RollingAverage
import com.disisot.app.domain.practice.StableValue
import com.disisot.app.domain.practice.ViewportMapper
import com.disisot.app.pose.PoseDetector
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DetectorStatus { LOADING, READY, FAILED }

enum class CameraStatus { STARTING, RUNNING, UNAVAILABLE }

data class PracticeUiState(
    val lessonTitle: LocalizedText? = null,
    val camera: CameraStatus = CameraStatus.STARTING,
    val detector: DetectorStatus = DetectorStatus.LOADING,
    val framing: FramingStatus = FramingStatus.NO_PERSON,
    val stats: PerformanceStats = PerformanceStats.EMPTY,
    /** Panel de rendimiento. Oculto al empezar: se abre con el botón FPS. Logcat lo registra siempre. */
    val hudVisible: Boolean = false,
    /** false si el usuario eligió el modelo a mano: entonces no se cambia solo. */
    val autoModel: Boolean = true,
)

/**
 * Modo espejo: recibe cuadros de la cámara, los pasa al detector, mide el rendimiento y decide
 * si el cuerpo entra completo en pantalla. Los hilos de la cámara y del detector llaman a
 * [onFrame] y al [PoseDetector.Listener]; la interfaz llama a [tick] cada medio segundo.
 */
class PracticeViewModel(
    private val lessonId: String,
    private val repository: LessonRepository,
    private val detector: PoseDetector,
    private val clock: () -> Long = SystemClock::uptimeMillis,
    private val log: (String) -> Unit = { Log.i(FPS_LOG_TAG, it) },
) : ViewModel(), PoseDetector.Listener, CameraListener {

    private val _state = MutableStateFlow(PracticeUiState())
    val state: StateFlow<PracticeUiState> = _state.asStateFlow()

    /** Última pose detectada. Va aparte para redibujar solo el esqueleto, a la velocidad de la cámara. */
    private val _pose = MutableStateFlow<DetectedPose?>(null)
    val pose: StateFlow<DetectedPose?> = _pose.asStateFlow()

    private val sensorMeter = RateMeter()
    private val cameraMeter = RateMeter()
    private val prepAverage = RollingAverage()
    private val poseMeter = RateMeter()
    private val inferenceAverage = RollingAverage()
    private val fallbackPolicy = ModelFallbackPolicy()
    private val framingCheck = FramingCheck()
    private val framing = StableValue(FramingStatus.NO_PERSON)

    @Volatile private var ready = false
    @Volatile private var model = PoseModel.FULL
    @Volatile private var delegate: InferenceDelegate? = null
    @Volatile private var autoFallback = false
    /** Acelerador elegido a mano en el panel; null = automático (GPU y luego CPU). */
    @Volatile private var delegatePreference: InferenceDelegate? = null
    @Volatile private var imageWidth = 0
    @Volatile private var imageHeight = 0
    @Volatile private var viewWidth = 0f
    @Volatile private var viewHeight = 0f
    private var lastLogMs = -1L

    init {
        detector.setListener(this)
        detector.start(model)
        viewModelScope.launch {
            val title = runCatching { repository.lesson(lessonId).summary.title }.getOrNull()
            _state.update { it.copy(lessonTitle = title) }
        }
    }

    // --- Cámara (hilo de análisis) ---

    override fun onFrame(frame: Bitmap, timestampMs: Long) {
        cameraMeter.mark(clock())
        if (ready) detector.detect(frame, timestampMs)
    }

    override fun onFrameAnalyzed(durationMs: Long, width: Int, height: Int) {
        prepAverage.add(durationMs)
        imageWidth = width
        imageHeight = height
    }

    override fun onSensorFrame() = sensorMeter.mark(clock())

    fun onCameraRunning() = _state.update { it.copy(camera = CameraStatus.RUNNING) }

    fun onCameraUnavailable() = _state.update { it.copy(camera = CameraStatus.UNAVAILABLE) }

    /** Tamaño en píxeles de la vista de la cámara; define qué parte de la imagen se ve. */
    fun onViewportChanged(width: Float, height: Float) {
        viewWidth = width
        viewHeight = height
    }

    // --- Detector (hilo del detector) ---

    override fun onReady(model: PoseModel, delegate: InferenceDelegate) {
        this.model = model
        this.delegate = delegate
        poseMeter.reset()
        inferenceAverage.reset()
        fallbackPolicy.reset()
        ready = true
        _state.update { it.copy(detector = DetectorStatus.READY) }
    }

    override fun onResult(pose: DetectedPose?) {
        val now = clock()
        poseMeter.mark(now)
        pose?.let { inferenceAverage.add(it.inferenceMs) }
        _pose.value = pose
        val status = framingCheck.evaluate(pose?.landmarks, visibleRegion(pose))
        val stable = framing.update(status, now)
        if (_state.value.framing != stable) _state.update { it.copy(framing = stable) }
    }

    override fun onError(error: Throwable) {
        ready = false
        _state.update { it.copy(detector = DetectorStatus.FAILED) }
    }

    // --- Interfaz ---

    /** Actualiza métricas, decide el cambio automático de modelo y escribe en Logcat cada 2 s. */
    fun tick() {
        val now = clock()
        if (ready && model == PoseModel.FULL && _state.value.autoModel) {
            if (fallbackPolicy.shouldFallBack(now, poseMeter.perSecond(now))) {
                autoFallback = true
                switchTo(PoseModel.LITE)
            }
        }
        val stats = PerformanceStats(
            sensorFps = sensorMeter.perSecond(now),
            cameraFps = cameraMeter.perSecond(now),
            prepMs = prepAverage.average(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            poseFps = poseMeter.perSecond(now),
            inferenceMs = inferenceAverage.average(),
            model = model,
            delegate = delegate,
            autoFallback = autoFallback,
        )
        _state.update { it.copy(stats = stats) }
        if (ready && (lastLogMs < 0 || now - lastLogMs >= LOG_INTERVAL_MS)) {
            lastLogMs = now
            log(stats.toLogLine())
        }
    }

    fun toggleHud() = _state.update { it.copy(hudVisible = !it.hudVisible) }

    /** Elección manual desde el panel: desactiva el cambio automático. */
    fun selectModel(selected: PoseModel) {
        _state.update { it.copy(autoModel = false) }
        autoFallback = false
        if (selected != model) switchTo(selected)
    }

    /** Elección manual del acelerador desde el panel, para comparar GPU y CPU en cada teléfono. */
    fun selectDelegate(selected: InferenceDelegate) {
        delegatePreference = selected
        if (selected != delegate) switchTo(model)
    }

    private fun switchTo(target: PoseModel) {
        ready = false
        model = target
        _state.update { it.copy(detector = DetectorStatus.LOADING) }
        detector.start(target, delegatePreference)
    }

    private fun visibleRegion(pose: DetectedPose?): NormalizedRect {
        if (pose == null || viewWidth <= 0f || viewHeight <= 0f) return NormalizedRect.FULL
        return ViewportMapper(pose.imageWidth, pose.imageHeight, viewWidth, viewHeight, mirrored = false).visibleRegion
    }

    override fun onCleared() {
        detector.setListener(null)
        detector.close()
    }

    companion object {
        const val FPS_LOG_TAG = "DanceFps"
        private const val LOG_INTERVAL_MS = 2_000L

        fun factory(lessonId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                PracticeViewModel(
                    lessonId = lessonId,
                    repository = container.lessonRepository,
                    detector = container.createPoseDetector(),
                )
            }
        }
    }
}
