package com.disisot.app.ui.practice

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.audio.CountSound
import com.disisot.app.camera.CameraListener
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.floor.footworkBeat
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.LocalizedText
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingCheck
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.GhostAligner
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.InstructorReference
import com.disisot.app.domain.practice.LowLightCheck
import com.disisot.app.domain.practice.ModelFallbackPolicy
import com.disisot.app.domain.practice.NormalizedRect
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.domain.practice.PracticeSession
import com.disisot.app.domain.practice.RateMeter
import com.disisot.app.domain.practice.RollingAverage
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.practice.SessionSnapshot
import com.disisot.app.domain.practice.StableValue
import com.disisot.app.domain.practice.ViewportMapper
import com.disisot.app.domain.practice.allowsDancing
import com.disisot.app.domain.scoring.FeedbackSmoother
import com.disisot.app.domain.scoring.JointAngles
import com.disisot.app.domain.scoring.PoseComparer
import com.disisot.app.domain.scoring.PracticeScore
import com.disisot.app.domain.scoring.ScoreKeeper
import com.disisot.app.domain.scoring.SegmentMatches
import com.disisot.app.pose.PoseDetector
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DetectorStatus { LOADING, READY, FAILED }

enum class CameraStatus { STARTING, RUNNING, UNAVAILABLE }

/** Video del instructor: dónde está y cómo mostrarlo. */
data class ReferenceVideoInfo(
    /** URI para el reproductor, p. ej. asset:///lessons/salsa-basico-lateral/video.mp4. */
    val uri: String,
    val aspectRatio: Float,
    /** true si el archivo ya viene espejado. */
    val sourceMirrored: Boolean,
)

/** Lo que la pantalla muestra de la sesión. Cambia como mucho una vez por tiempo de la cuenta. */
data class SessionView(
    val phase: SessionPhase = SessionPhase.WAITING,
    val count: Int? = null,
    val lap: Int = 0,
    val laps: Int = PracticeSession.DEFAULT_LAPS,
    val interrupted: Boolean = false,
    val speed: Float = 1f,
    val loop: Boolean = false,
    /** Puntaje acumulado; solo se muestra en pausa y al terminar (null mientras se baila o sin datos). */
    val score: PracticeScore? = null,
)

data class PracticeUiState(
    val lessonTitle: LocalizedText? = null,
    val lessonFailed: Boolean = false,
    val countsPerCycle: Int = 8,
    val stepCounts: Set<Int> = emptySet(),
    val video: ReferenceVideoInfo? = null,
    val videoVisible: Boolean = true,
    /** Pasos vistos desde arriba; null si la lección no los trae. */
    val footwork: Footwork? = null,
    val floorVisible: Boolean = true,
    val session: SessionView = SessionView(),
    /** La cámara entrega pocos cuadros por falta de luz. */
    val lowLight: Boolean = false,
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
 * Modo espejo: recibe cuadros de la cámara, los pasa al detector, mide el rendimiento, decide si
 * el cuerpo entra completo en pantalla y lleva la sesión (cuenta, silueta del instructor, voz).
 *
 * Hilos: la cámara y el detector llaman a [onFrame] y al [PoseDetector.Listener]; la interfaz
 * llama a [onDisplayFrame] en cada cuadro de pantalla y a [tick] cada medio segundo.
 */
class PracticeViewModel(
    private val lessonId: String,
    private val repository: LessonRepository,
    private val detector: PoseDetector,
    private val countSound: CountSound,
    private val clock: () -> Long = SystemClock::uptimeMillis,
    private val log: (String) -> Unit = { Log.i(FPS_LOG_TAG, it) },
) : ViewModel(), PoseDetector.Listener, CameraListener {

    private val _state = MutableStateFlow(PracticeUiState())
    val state: StateFlow<PracticeUiState> = _state.asStateFlow()

    /** Última pose detectada. Va aparte para redibujar solo el esqueleto, a la velocidad de la cámara. */
    private val _pose = MutableStateFlow<DetectedPose?>(null)
    val pose: StateFlow<DetectedPose?> = _pose.asStateFlow()

    /** Silueta del instructor colocada sobre el usuario, en coordenadas de la imagen de la cámara. */
    private val _ghost = MutableStateFlow<DetectedPose?>(null)
    val ghost: StateFlow<DetectedPose?> = _ghost.asStateFlow()

    /** Color de cada segmento del esqueleto según su parecido con el instructor; null si no se baila. */
    private val _feedback = MutableStateFlow<SegmentMatches?>(null)
    val feedback: StateFlow<SegmentMatches?> = _feedback.asStateFlow()

    /** Tiempo de la vista superior (tiempos desde el primer 1), en cada cuadro de pantalla. */
    private val _floorBeat = MutableStateFlow(-1.0)
    val floorBeat: StateFlow<Double> = _floorBeat.asStateFlow()

    /** Estado de la sesión en cada cuadro de pantalla, para sincronizar el video. */
    private val _snapshot = MutableStateFlow<SessionSnapshot?>(null)
    val snapshot: StateFlow<SessionSnapshot?> = _snapshot.asStateFlow()

    private val sensorMeter = RateMeter()
    private val cameraMeter = RateMeter()
    private val prepAverage = RollingAverage()
    private val poseMeter = RateMeter()
    private val inferenceAverage = RollingAverage()
    private val fallbackPolicy = ModelFallbackPolicy()
    private val framingCheck = FramingCheck()
    @Volatile private var framing = StableValue(FramingStatus.NO_PERSON)

    // Se crean al cargar la lección. La sesión solo se usa en el hilo principal.
    private var lesson: Lesson? = null
    private var session: PracticeSession? = null
    @Volatile private var aligner: GhostAligner? = null
    private var comparer: PoseComparer? = null
    private val smoother = FeedbackSmoother()
    private val scoreKeeper = ScoreKeeper()
    private var lastCompared: DetectedPose? = null
    private val lowLightCheck = LowLightCheck()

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
        countSound.prepare()
        viewModelScope.launch {
            val loaded = runCatching { repository.lesson(lessonId) }.getOrNull()
            if (loaded == null) {
                _state.update { it.copy(lessonFailed = true) }
                return@launch
            }
            lesson = loaded
            aligner = GhostAligner(InstructorReference.from(loaded))
            comparer = PoseComparer.forLesson(loaded)
            session = PracticeSession.forLesson(loaded)
            _state.update {
                it.copy(
                    lessonTitle = loaded.summary.title,
                    countsPerCycle = loaded.summary.countsPerCycle,
                    stepCounts = loaded.summary.stepCounts,
                    video = ReferenceVideoInfo(
                        uri = "asset:///${loaded.folder}/${loaded.video.file}",
                        aspectRatio = loaded.video.aspectRatio,
                        sourceMirrored = loaded.video.mirrored,
                    ),
                    footwork = loaded.floor?.let(::Footwork),
                )
            }
            advance()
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
        if (pose != null) aligner?.let { synchronized(it) { it.observe(pose, now) } }
        val status = framingCheck.evaluate(pose?.landmarks, visibleRegion(pose))
        val stable = framing.update(status, now)
        if (_state.value.framing != stable) _state.update { it.copy(framing = stable) }
    }

    override fun onError(error: Throwable) {
        ready = false
        _state.update { it.copy(detector = DetectorStatus.FAILED) }
    }

    // --- Sesión (hilo principal) ---

    /** Llamar en cada cuadro de pantalla: avanza la cuenta, dice el número y mueve la silueta. */
    fun onDisplayFrame() = advance()

    fun togglePause() = act { togglePause(clock()) }

    fun selectSpeed(speed: Float) = act { setSpeed(speed, clock()) }

    fun toggleLoop() = act { setLoop(!loop) }

    fun restart() {
        scoreKeeper.reset()
        act { restart() }
    }

    fun toggleVideo() = _state.update { it.copy(videoVisible = !it.videoVisible) }

    fun toggleFloor() = _state.update { it.copy(floorVisible = !it.floorVisible) }

    /**
     * La pantalla dejó de verse (otra app, pantalla apagada): se detiene como si salieras del
     * cuadro y se olvida el encuadre, que ya no es válido sin cámara.
     */
    fun onStop() {
        session?.interrupt(clock())
        framing = StableValue(FramingStatus.NO_PERSON)
        _pose.value = null
        _state.update { it.copy(framing = FramingStatus.NO_PERSON) }
        advance()
    }

    private inline fun act(change: PracticeSession.() -> Unit) {
        session?.change() ?: return
        advance()
    }

    private fun advance() {
        val session = session ?: return
        val lesson = lesson ?: return
        val now = clock()
        val current = _state.value
        val canDance = current.camera == CameraStatus.RUNNING &&
            current.detector != DetectorStatus.FAILED &&
            current.framing.allowsDancing()
        val snapshot = session.update(now, canDance)
        snapshot.cue?.let(countSound::play)
        _snapshot.value = snapshot
        if (lesson.floor != null) _floorBeat.value = snapshot.footworkBeat(lesson.summary.bpm)
        placeGhost(lesson, snapshot.lessonTimeMs, now)
        compare(session, snapshot, canDance, now)
        val view = SessionView(
            phase = snapshot.phase,
            count = snapshot.count,
            lap = snapshot.lap,
            laps = PracticeSession.DEFAULT_LAPS,
            interrupted = snapshot.interrupted,
            speed = snapshot.speed,
            loop = snapshot.loop,
            score = if (snapshot.phase == SessionPhase.PAUSED || snapshot.phase == SessionPhase.FINISHED) scoreKeeper.score() else null,
        )
        if (current.session != view) _state.update { it.copy(session = view) }
    }

    /**
     * Compara cada pose nueva con el instructor en el instante en que se tomó el cuadro (no en
     * el que terminó de procesarse: la detección tarda 30–100 ms). Solo mientras se baila con el
     * cuerpo en cuadro; la entrada 5-6-7-8 no cuenta.
     */
    private fun compare(session: PracticeSession, snapshot: SessionSnapshot, canDance: Boolean, now: Long) {
        if (snapshot.phase != SessionPhase.DANCING) {
            if (_feedback.value != null) {
                _feedback.value = null
                smoother.reset()
            }
            return
        }
        val latest = _pose.value
        if (latest != null && latest !== lastCompared && canDance) {
            lastCompared = latest
            val lessonTime = session.danceTimeAt(latest.timestampMs)
            if (lessonTime != null) {
                val angles = JointAngles.measure(latest.landmarks, latest.imageWidth.toFloat(), latest.imageHeight.toFloat())
                comparer?.compare(angles, lessonTime, snapshot.speed)?.let { comparison ->
                    scoreKeeper.add(comparison)
                    smoother.update(comparison, now)
                }
            }
        }
        _feedback.value = smoother.matches(now)
    }

    private fun placeGhost(lesson: Lesson, lessonTimeMs: Long, now: Long) {
        val aligner = aligner ?: return
        val width = imageWidth
        val height = imageHeight
        if (width <= 0 || height <= 0) return
        val frame = lesson.frameAt(lessonTimeMs)
        _ghost.value = synchronized(aligner) { aligner.place(frame, width, height, now) }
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
        val lowLight = lowLightCheck.update(stats.sensorFps, now)
        _state.update { it.copy(stats = stats, lowLight = lowLight) }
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
        countSound.close()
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
                    countSound = container.createCountSound(),
                )
            }
        }
    }
}
