package com.disisot.app.ui.practice

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.audio.MixSettings
import com.disisot.app.audio.PracticeAudio
import com.disisot.app.data.lesson.LessonCatalog
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.data.settings.SoundSettings
import com.disisot.app.domain.practice.SoundTimeline
import com.disisot.app.domain.rhythm.LessonRhythm
import kotlinx.coroutines.flow.MutableStateFlow
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.practice.standingPose
import com.disisot.app.domain.scoring.AngleGroup
import com.disisot.app.domain.scoring.BodyAngle
import com.disisot.app.domain.scoring.Match
import com.disisot.app.pose.PoseDetector
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.FakeLessonRepository
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.testing.FakeSoundPreferences
import com.disisot.app.testing.MainDispatcherRule
import com.disisot.app.testing.lessonJson
import com.disisot.app.testing.stepsOnlyJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric solo porque [PracticeViewModel.onFrame] recibe un Bitmap real. */
@RunWith(RobolectricTestRunner::class)
class PracticeViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class FakePoseDetector : PoseDetector {
        var current: PoseDetector.Listener? = null
            private set
        val started = mutableListOf<PoseModel>()
        val delegates = mutableListOf<InferenceDelegate?>()
        var framesDetected = 0
        var closed = false

        override fun setListener(listener: PoseDetector.Listener?) { current = listener }
        override fun start(model: PoseModel, delegate: InferenceDelegate?) {
            started += model
            delegates += delegate
        }
        override fun detect(frame: Bitmap, timestampMs: Long) { framesDetected++ }
        override fun close() { closed = true }

        fun ready(model: PoseModel, delegate: InferenceDelegate = InferenceDelegate.GPU) =
            current!!.onReady(model, delegate)

        fun emit(pose: DetectedPose?) = current!!.onResult(pose)
    }

    /** Audio de mentira: guarda lo que el ViewModel le pide. [played]: los números de la cuenta. */
    private class FakePracticeAudio : PracticeAudio {
        var rhythm: LessonRhythm? = null
        val prepared get() = rhythm != null
        val played = mutableListOf<Int>()
        val timelines = mutableListOf<SoundTimeline>()
        var mix: MixSettings? = null
        var offsets: Map<String, Int> = emptyMap()
        var started = 0
        var stopped = 0
        var closed = false
        override var musicReady = false
        override var startLeadMs = 0L
        override var onInterrupted: (() -> Unit)? = null
        override fun prepare(rhythm: LessonRhythm, bpm: Int, countsPerCycle: Int) { this.rhythm = rhythm }
        override fun setSettings(settings: MixSettings) { mix = settings }
        override fun setLatencyOffsets(offsets: Map<String, Int>) { this.offsets = offsets }
        override fun update(timeline: SoundTimeline, cue: Int?) {
            if (timelines.lastOrNull() != timeline) timelines += timeline
            cue?.let(played::add)
        }
        override fun start() { started++ }
        override fun stop() { stopped++ }
        override fun close() { closed = true }
    }

    private val lesson = LessonParser().parseLesson(lessonJson(id = "uno"), "lessons/uno")
    private val repository = FakeLessonRepository(
        catalogResult = Result.success(LessonCatalog(listOf(lesson.summary))),
        lessons = mapOf("uno" to lesson),
    )
    private val detector = FakePoseDetector()
    private val sound = FakePracticeAudio()
    private val soundPreferences = FakeSoundPreferences()
    private val logs = mutableListOf<String>()
    private var now = 0L
    private val frame = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun newViewModel() = PracticeViewModel(
        lessonId = "uno",
        repository = repository,
        detector = detector,
        audio = sound,
        soundPreferences = soundPreferences,
        clock = { now },
        log = { logs += it },
    )

    private fun pose(inferenceMs: Long = 20) =
        DetectedPose(standingPose(), imageWidth = 360, imageHeight = 640, timestampMs = now, inferenceMs = inferenceMs)

    /** Simula [durationMs] con cuadros de cámara y resultados a las frecuencias dadas, y un tick cada 500 ms. */
    private fun PracticeViewModel.run(durationMs: Long, cameraFps: Int, poseFps: Int, result: () -> DetectedPose? = { pose() }) {
        val end = now + durationMs
        var nextFrame = now
        var nextPose = now
        var nextTick = now + 500
        while (now < end) {
            if (now >= nextFrame) {
                onSensorFrame()
                onFrame(frame, now)
                onFrameAnalyzed(durationMs = 7, width = 640, height = 360)
                nextFrame += 1000L / cameraFps
            }
            if (now >= nextPose) { detector.emit(result()); nextPose += 1000L / poseFps }
            if (now >= nextTick) { tick(); nextTick += 500 }
            now++
        }
    }

    @Test
    fun `arranca con el modelo full y carga el titulo de la leccion`() {
        val vm = newViewModel()
        assertEquals(listOf(PoseModel.FULL), detector.started)
        assertEquals(DetectorStatus.LOADING, vm.state.value.detector)
        assertNotNull(vm.state.value.lessonTitle)
    }

    @Test
    fun `no envia cuadros al detector hasta que el modelo esta listo`() {
        val vm = newViewModel()
        vm.onFrame(frame, 1)
        assertEquals(0, detector.framesDetected)
        detector.ready(PoseModel.FULL)
        vm.onFrame(frame, 2)
        assertEquals(1, detector.framesDetected)
        assertEquals(DetectorStatus.READY, vm.state.value.detector)
    }

    @Test
    fun `cuerpo completo termina en listo y sin persona pide colocarse`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 1_000, cameraFps = 30, poseFps = 30)
        assertEquals(FramingStatus.OK, vm.state.value.framing)
        assertNotNull(vm.pose.value)

        vm.run(durationMs = 1_000, cameraFps = 30, poseFps = 30) { null }
        assertEquals(FramingStatus.NO_PERSON, vm.state.value.framing)
    }

    @Test
    fun `el encuadre considera el recorte de la pantalla`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        // Imagen 16:9 vertical en una pantalla mucho más angosta: los lados quedan fuera.
        vm.onViewportChanged(300f, 1200f)
        val offCenter = { DetectedPose(standingPose(centerX = 0.78f), 360, 640, now, 20) }
        vm.run(durationMs = 1_000, cameraFps = 30, poseFps = 30, result = offCenter)
        assertEquals(FramingStatus.MOVE_TO_CENTER, vm.state.value.framing)
    }

    @Test
    fun `mide fps de camara y de poses y la inferencia promedio`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 3_000, cameraFps = 30, poseFps = 20) { pose(inferenceMs = 25) }
        val stats = vm.state.value.stats
        assertEquals(30f, stats.sensorFps, 1.5f)
        assertEquals(30f, stats.cameraFps, 1.5f)
        assertEquals(7f, stats.prepMs, 0.01f)
        assertEquals(640, stats.imageWidth)
        assertEquals(360, stats.imageHeight)
        assertEquals(20f, stats.poseFps, 1.5f)
        assertEquals(25f, stats.inferenceMs, 0.01f)
        assertEquals(PoseModel.FULL, stats.model)
        assertEquals(InferenceDelegate.GPU, stats.delegate)
    }

    @Test
    fun `cambia solo a lite si full va lento por tres segundos`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 4_000, cameraFps = 30, poseFps = 10)
        assertEquals(listOf(PoseModel.FULL), detector.started)

        vm.run(durationMs = 2_000, cameraFps = 30, poseFps = 10)
        assertEquals(listOf(PoseModel.FULL, PoseModel.LITE), detector.started)
        assertEquals(DetectorStatus.LOADING, vm.state.value.detector)

        detector.ready(PoseModel.LITE)
        vm.run(durationMs = 1_000, cameraFps = 30, poseFps = 28)
        assertEquals(PoseModel.LITE, vm.state.value.stats.model)
        assertTrue(vm.state.value.stats.autoFallback)
    }

    @Test
    fun `si va rapido se queda en full`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 8_000, cameraFps = 30, poseFps = 25)
        assertEquals(listOf(PoseModel.FULL), detector.started)
    }

    @Test
    fun `elegir el modelo a mano desactiva el cambio automatico`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.selectModel(PoseModel.FULL)
        vm.run(durationMs = 8_000, cameraFps = 30, poseFps = 8)
        assertEquals(listOf(PoseModel.FULL), detector.started)
        assertFalse(vm.state.value.autoModel)

        vm.selectModel(PoseModel.LITE)
        assertEquals(listOf(PoseModel.FULL, PoseModel.LITE), detector.started)
        assertFalse(vm.state.value.stats.autoFallback)
    }

    @Test
    fun `elegir cpu reinicia el modelo actual con ese acelerador`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL, InferenceDelegate.GPU)
        vm.selectDelegate(InferenceDelegate.CPU)
        assertEquals(listOf(PoseModel.FULL, PoseModel.FULL), detector.started)
        assertEquals(listOf(null, InferenceDelegate.CPU), detector.delegates)
        assertEquals(DetectorStatus.LOADING, vm.state.value.detector)

        // Elegir el que ya está en uso no reinicia nada.
        detector.ready(PoseModel.FULL, InferenceDelegate.CPU)
        vm.selectDelegate(InferenceDelegate.CPU)
        assertEquals(2, detector.started.size)
    }

    @Test
    fun `el cambio automatico a lite conserva el acelerador elegido`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL, InferenceDelegate.GPU)
        vm.selectDelegate(InferenceDelegate.CPU)
        detector.ready(PoseModel.FULL, InferenceDelegate.CPU)
        vm.run(durationMs = 6_000, cameraFps = 30, poseFps = 10)
        assertEquals(PoseModel.LITE, detector.started.last())
        assertEquals(InferenceDelegate.CPU, detector.delegates.last())
    }

    @Test
    fun `escribe el rendimiento en logcat cada dos segundos`() {
        val vm = newViewModel()
        vm.run(durationMs = 1_000, cameraFps = 30, poseFps = 30)
        assertTrue("sin modelo listo no hay nada que medir", logs.isEmpty())
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 4_600, cameraFps = 30, poseFps = 30)
        assertEquals(3, logs.size)
        assertTrue(logs.first(), logs.first().startsWith("sensor="))
    }

    @Test
    fun `panel de rendimiento se muestra y se oculta`() {
        val vm = newViewModel()
        assertFalse(vm.state.value.hudVisible)
        vm.toggleHud()
        assertTrue(vm.state.value.hudVisible)
    }

    @Test
    fun `error del detector se muestra como fallo`() {
        val vm = newViewModel()
        detector.current!!.onError(IllegalStateException("sin GPU ni CPU"))
        assertEquals(DetectorStatus.FAILED, vm.state.value.detector)
    }

    @Test
    fun `al cerrar la pantalla libera el detector`() {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { newViewModel() } })[PracticeViewModel::class]
        store.clear()
        assertTrue(detector.closed)
        assertEquals(null, detector.current)
    }
    // --- Sesión: cuenta, voz, silueta y controles (con la lección real 1, a 100 bpm) ---

    private val salsa = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-adelante-atras")
    }

    private fun sessionViewModel(lesson: Lesson = salsa): PracticeViewModel {
        val repository = FakeLessonRepository(
            catalogResult = Result.success(LessonCatalog(listOf(lesson.summary))),
            lessons = mapOf(lesson.id to lesson),
        )
        return PracticeViewModel(lesson.id, repository, detector, sound, soundPreferences, clock = { now }, log = {}).also {
            it.onCameraRunning()
            detector.ready(PoseModel.FULL)
        }
    }

    private fun userPose() = DetectedPose(standingPose(), imageWidth = 360, imageHeight = 640, timestampMs = now, inferenceMs = 20)

    /** El usuario haciendo exactamente lo que hace el instructor en este momento de la lección. */
    private fun PracticeViewModel.likeInstructor(): DetectedPose {
        val frame = salsa.instructor!!.frameAt(snapshot.value?.lessonTimeMs ?: 0L)
        // El video es 720 × 1280 y la cámara 360 × 640: misma proporción, mismas coordenadas.
        return DetectedPose(frame.landmarks, imageWidth = 360, imageHeight = 640, timestampMs = now, inferenceMs = 20)
    }

    /** Cámara y poses a 30 fps y pantalla a 60 Hz durante [durationMs]. */
    private fun PracticeViewModel.dance(
        durationMs: Long,
        person: Boolean = true,
        moves: PracticeViewModel.() -> DetectedPose = { userPose() },
    ) {
        val end = now + durationMs
        while (now < end) {
            if (now % 33 == 0L) {
                onFrameAnalyzed(durationMs = 7, width = 360, height = 640)
                detector.emit(if (person) moves() else null)
            }
            if (now % 16 == 0L) onDisplayFrame()
            now++
        }
    }

    /** Encuadre estable (0.6 s) + 1 s quieto + entrada de 4 tiempos a 100 bpm (2.4 s). */
    private fun PracticeViewModel.untilDancing(moves: PracticeViewModel.() -> DetectedPose = { userPose() }) {
        dance(1_700, moves = moves)
        assertEquals(SessionPhase.COUNT_IN, state.value.session.phase)
        assertNull("en la entrada no hay colores", feedback.value)
        dance(2_400, moves = moves)
        assertEquals(SessionPhase.DANCING, state.value.session.phase)
    }

    @Test
    fun `al verte arranca sola y la voz cuenta cinco seis siete ocho y uno`() {
        val vm = sessionViewModel()
        assertTrue(sound.prepared)
        vm.dance(1_500)
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
        assertTrue(sound.played.isEmpty())

        vm.dance(200)
        assertEquals(SessionPhase.COUNT_IN, vm.state.value.session.phase)
        assertEquals(listOf(5), sound.played)
        vm.dance(2_400)
        assertEquals(SessionPhase.DANCING, vm.state.value.session.phase)
        assertEquals(1, vm.state.value.session.count)
        assertEquals(listOf(5, 6, 7, 8, 1), sound.played)
    }

    @Test
    fun `la silueta del instructor se coloca sobre tu cuerpo y se mueve`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        val ghost = vm.ghost.value!!
        assertEquals(360, ghost.imageWidth)
        assertEquals(640, ghost.imageHeight)
        val user = userPose()
        fun hipX(p: DetectedPose) = (p[PoseLandmark.LEFT_HIP].x + p[PoseLandmark.RIGHT_HIP].x) / 2f
        assertEquals(hipX(user), hipX(ghost), 0.08f)

        vm.dance(300) // medio tiempo después la pose del instructor es otra
        assertNotEquals(ghost.landmarks, vm.ghost.value!!.landmarks)
    }

    @Test
    fun `salir del cuadro pausa y al volver cuenta de nuevo`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        // 0.6 s hasta que el encuadre cambia a "no te vemos" + 2 s de gracia.
        vm.dance(2_800, person = false)
        val waiting = vm.state.value.session
        assertEquals(SessionPhase.WAITING, waiting.phase)
        assertTrue(waiting.interrupted)
        assertNull(waiting.count)

        sound.played.clear()
        vm.untilDancing()
        assertEquals(listOf(5, 6, 7, 8, 1), sound.played)
        assertFalse(vm.state.value.session.interrupted)
    }

    @Test
    fun `pausa velocidad y bucle desde los controles`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        vm.togglePause()
        assertEquals(SessionPhase.PAUSED, vm.state.value.session.phase)
        vm.dance(3_000)
        assertEquals("la pausa manual no se reanuda sola", SessionPhase.PAUSED, vm.state.value.session.phase)

        vm.selectSpeed(0.5f)
        vm.toggleLoop()
        assertEquals(0.5f, vm.state.value.session.speed)
        assertTrue(vm.state.value.session.loop)

        vm.togglePause()
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
        vm.dance(1_100)
        assertEquals(SessionPhase.COUNT_IN, vm.state.value.session.phase)
        vm.dance(4_000) // a media velocidad la entrada dura el doble
        assertEquals(SessionPhase.COUNT_IN, vm.state.value.session.phase)
        vm.dance(900)
        assertEquals(SessionPhase.DANCING, vm.state.value.session.phase)
    }

    @Test
    fun `sin bucle termina tras cuatro vueltas y otra vez vuelve a empezar`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        vm.dance(4 * 4_800L - 100)
        assertEquals(SessionPhase.DANCING, vm.state.value.session.phase)
        assertEquals(3, vm.state.value.session.lap)
        vm.dance(200)
        assertEquals(SessionPhase.FINISHED, vm.state.value.session.phase)

        vm.restart()
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
        vm.dance(1_100)
        assertEquals(SessionPhase.COUNT_IN, vm.state.value.session.phase)
        assertEquals(0, vm.state.value.session.lap)
    }

    @Test
    fun `al salir de la app se detiene y olvida el encuadre`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        vm.onStop()
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
        assertTrue(vm.state.value.session.interrupted)
        assertEquals(FramingStatus.NO_PERSON, vm.state.value.framing)
        assertNull(vm.pose.value)
        // Sin poses nuevas no arranca aunque el último encuadre fuera bueno.
        repeat(100) { now += 16; vm.onDisplayFrame() }
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
    }

    @Test
    fun `el video apunta al archivo de la leccion y se puede ocultar`() {
        val vm = sessionViewModel()
        val video = vm.state.value.video!!
        assertEquals("asset:///lessons/salsa-basico-adelante-atras/video.mp4", video.uri)
        assertEquals(720f / 1280f, video.aspectRatio, 0.001f)
        assertFalse(video.sourceMirrored)
        assertTrue(vm.state.value.videoVisible)
        vm.toggleVideo()
        assertFalse(vm.state.value.videoVisible)
    }

    @Test
    fun `la vista superior viene de la leccion y se puede ocultar`() {
        val vm = sessionViewModel()
        val footwork = vm.state.value.footwork!!
        assertEquals(listOf(1, 2, 3, 5, 6, 7), footwork.plan.steps.map { it.count })
        assertTrue(vm.state.value.floorVisible)
        vm.toggleFloor()
        assertFalse(vm.state.value.floorVisible)
        vm.toggleFloor()
        assertTrue(vm.state.value.floorVisible)
    }

    @Test
    fun `la vista superior espera en la salida y luego sigue la cuenta`() {
        val vm = sessionViewModel()
        vm.dance(500)
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
        // Pies en la posición de salida, con el paso del 1 como siguiente.
        assertEquals(-1.0, vm.floorBeat.value, 1e-9)
        assertEquals(1, vm.state.value.footwork!!.stateAt(vm.floorBeat.value).upcoming.count)

        vm.untilDancing()
        val start = vm.floorBeat.value
        vm.dance(1_200) // dos tiempos a 100 bpm
        assertEquals(2.0, vm.floorBeat.value - start, 0.05)
    }

    @Test
    fun `el video sigue el tiempo de la sesion`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        val first = vm.snapshot.value!!
        vm.dance(1_000)
        val later = vm.snapshot.value!!
        assertEquals(SessionPhase.DANCING, later.phase)
        assertEquals(1_000.0, (later.lessonTimeMs - first.lessonTimeMs).toDouble(), 20.0)
    }

    @Test
    fun `si la leccion no carga lo dice y no arranca nada`() {
        val repository = FakeLessonRepository(catalogResult = Result.success(LessonCatalog(emptyList())))
        val vm = PracticeViewModel("no-existe", repository, detector, sound, soundPreferences, clock = { now }, log = {})
        vm.onDisplayFrame()
        assertTrue(vm.state.value.lessonFailed)
        assertNull(vm.ghost.value)
        assertEquals(SessionPhase.WAITING, vm.state.value.session.phase)
    }

    @Test
    fun `al cerrar la pantalla libera el audio`() {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { newViewModel() } })[PracticeViewModel::class]
        store.clear()
        assertTrue(sound.closed)
    }

    // --- Fase 4: comparación, colores y puntaje ---

    @Test
    fun `bailar igual que el instructor pinta todo de verde y da casi cien`() {
        val vm = sessionViewModel()
        vm.untilDancing { likeInstructor() }
        vm.dance(2_000) { likeInstructor() }
        val matches = vm.feedback.value!!
        assertTrue(matches.values.toString(), matches.values.all { it == Match.GOOD })

        vm.dance(4 * 4_800L) { likeInstructor() }
        assertEquals(SessionPhase.FINISHED, vm.state.value.session.phase)
        val score = vm.state.value.session.score!!
        assertTrue("$score", score.overall >= 95)
        assertNull("sin colores fuera del baile", vm.feedback.value)
    }

    @Test
    fun `con los brazos abajo los brazos se pintan de rosa y bajan el puntaje`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        vm.dance(2_000)
        val matches = vm.feedback.value!!
        assertEquals(Match.OFF, matches[BodyAngle.LEFT_ELBOW_ANGLE])
        assertEquals(Match.OFF, matches[BodyAngle.RIGHT_ELBOW_ANGLE])
        assertEquals(Match.GOOD, matches[BodyAngle.TORSO_TILT])

        vm.togglePause()
        val score = vm.state.value.session.score!!
        // Hombros bien (el brazo baja pegado al cuerpo, como el instructor), codos mal: la mitad.
        assertEquals(Match.GOOD, matches[BodyAngle.LEFT_SHOULDER_ANGLE])
        assertTrue("$score", score.arms!! <= 55)
        assertTrue("$score", score.posture!! > score.arms!!)
        assertEquals(AngleGroup.ARMS, score.weakest)
    }

    @Test
    fun `otra vez empieza el puntaje de cero`() {
        val vm = sessionViewModel()
        vm.untilDancing { likeInstructor() }
        vm.dance(4 * 4_800L) { likeInstructor() }
        assertEquals(SessionPhase.FINISHED, vm.state.value.session.phase)

        vm.restart()
        assertNull(vm.state.value.session.score)
        vm.untilDancing()
        vm.dance(2_000) // brazos abajo
        vm.togglePause()
        // Sin reiniciar, las 4 vueltas perfectas dejarían los brazos cerca de 95.
        assertTrue("solo cuenta la práctica nueva", vm.state.value.session.score!!.arms!! <= 55)
    }

    @Test
    fun `fuera del cuadro no suma al puntaje`() {
        val vm = sessionViewModel()
        vm.untilDancing { likeInstructor() }
        vm.dance(1_000) { likeInstructor() }
        // Sale del cuadro: en los 2 s de gracia no se compara nada.
        vm.dance(2_000, person = false)
        vm.dance(2_000) { likeInstructor() }
        vm.togglePause()
        assertTrue(vm.state.value.session.score!!.overall >= 95)
    }

    // --- Fase 7: coreografías de solo pasos (sin instructor) ---

    @Test
    fun `una coreografia de solo pasos se practica sin silueta, sin video y sin puntaje`() {
        val steps = LessonParser().parseLesson(stepsOnlyJson(bpm = 100, song = null), "comunidad/c-basico")
        val vm = sessionViewModel(steps)
        val loaded = vm.state.value
        assertTrue(loaded.stepsOnly)
        assertNull(loaded.video)
        assertNotNull(loaded.footwork)
        assertNull("sin video no hay dónde dibujar el piso de frente", loaded.floor)

        vm.untilDancing()
        assertEquals(listOf(5, 6, 7, 8, 1), sound.played)
        vm.dance(2_000)
        assertNull(vm.ghost.value)
        assertNull(vm.ghostPlacement.value)
        assertNull("sin instructor no hay colores", vm.feedback.value)
        assertTrue("la vista superior sigue la cuenta", vm.floorBeat.value > 2.0)

        // Una vuelta dura un ciclo de la cuenta: 8 tiempos a 100 bpm = 4.8 s.
        vm.dance(4 * 4_800L)
        assertEquals(SessionPhase.FINISHED, vm.state.value.session.phase)
        assertNull(vm.state.value.session.score)
    }

    @Test
    fun `con poca luz avisa y con luz se quita`() {
        val vm = newViewModel()
        detector.ready(PoseModel.FULL)
        vm.run(durationMs = 4_000, cameraFps = 10, poseFps = 10)
        assertTrue(vm.state.value.lowLight)
        vm.run(durationMs = 5_000, cameraFps = 30, poseFps = 30)
        assertFalse(vm.state.value.lowLight)
    }

    // --- Fase 6: música ---

    @Test
    fun `prepara el ritmo de la leccion y abre y suelta el audio con la pantalla`() {
        val vm = sessionViewModel()
        assertEquals(salsa.rhythm, sound.rhythm)
        assertEquals(MixSettings(), sound.mix)
        vm.onStart()
        assertEquals(1, sound.started)
        vm.onStop()
        assertEquals(1, sound.stopped)
    }

    @Test
    fun `con musica la entrada dura una vuelta y el audio sigue el reloj de la sesion`() {
        sound.musicReady = true
        val vm = sessionViewModel()
        vm.dance(1_700)
        assertEquals(SessionPhase.COUNT_IN, vm.state.value.session.phase)
        assertEquals(1, vm.state.value.session.count)
        assertTrue("los primeros 4 tiempos son solo ritmo", sound.played.isEmpty())
        vm.dance(4_800)
        assertEquals(SessionPhase.DANCING, vm.state.value.session.phase)
        assertEquals(listOf(5, 6, 7, 8, 1), sound.played)

        val line = sound.timelines.last()
        assertTrue(line.running)
        assertEquals(-4_800L, line.musicFromMs)
        assertEquals(-2_400L, line.voiceFromMs)
        assertEquals(vm.snapshot.value!!.elapsedMs.toDouble(), line.elapsedAt(now.toDouble()), 20.0)
    }

    @Test
    fun `sin musica la entrada vuelve a ser de cuatro tiempos y queda guardado`() {
        sound.musicReady = true
        val vm = sessionViewModel()
        vm.setMusic(false)
        assertFalse(vm.state.value.sound.music)
        assertFalse(sound.mix!!.music)
        assertFalse(soundPreferences.settings.value.mix.music)
        vm.dance(1_700)
        assertEquals(5, vm.state.value.session.count)
        assertEquals(-2_400L, sound.timelines.last().musicFromMs)
    }

    @Test
    fun `si la musica no esta lista la entrada es la de siempre`() {
        sound.musicReady = false
        val vm = sessionViewModel()
        vm.dance(1_700)
        assertEquals(5, vm.state.value.session.count)
    }

    @Test
    fun `el reloj arranca con el adelanto del audio para no perder el primer golpe`() {
        sound.musicReady = true
        sound.startLeadMs = 120
        val vm = sessionViewModel()
        vm.dance(1_700)
        val line = sound.timelines.last { it.running }
        val startedAt = line.anchorRealMs - 120
        assertTrue(startedAt in (now - 1_700)..now)
        assertEquals(-4_800L, line.anchorElapsedMs)
    }

    @Test
    fun `una llamada pausa la practica y no se reanuda sola`() {
        val vm = sessionViewModel()
        vm.untilDancing()
        sound.onInterrupted!!.invoke()
        assertEquals(SessionPhase.PAUSED, vm.state.value.session.phase)
        assertFalse(sound.timelines.last().running)
        vm.dance(3_000)
        assertEquals(SessionPhase.PAUSED, vm.state.value.session.phase)
    }

    @Test
    fun `el panel sonido cambia al instante y guarda el volumen al soltar`() {
        val vm = sessionViewModel()
        assertFalse(vm.state.value.soundPanelVisible)
        vm.toggleSoundPanel()
        assertTrue(vm.state.value.soundPanelVisible)

        vm.setMusicVolume(0.3f)
        vm.setMusicVolume(0.35f)
        assertEquals(0.35f, vm.state.value.sound.musicVolume)
        assertEquals(0.35f, sound.mix!!.musicVolume)
        assertEquals("se guarda al soltar", MixSettings.DEFAULT_MUSIC_VOLUME, soundPreferences.settings.value.mix.musicVolume)
        vm.onSoundChangeFinished()
        assertEquals(0.35f, soundPreferences.settings.value.mix.musicVolume)

        vm.setVoice(false)
        assertFalse(soundPreferences.settings.value.mix.voice)
        vm.setVoiceVolume(1.4f)
        assertEquals(1f, vm.state.value.sound.voiceVolume)
    }

    @Test
    fun `con el control remoto no hay soltar, el volumen se guarda al cerrar el panel o al salir`() {
        val vm = sessionViewModel()
        vm.toggleSoundPanel()
        vm.setVoiceVolume(0.4f)
        assertEquals(MixSettings.DEFAULT_VOICE_VOLUME, soundPreferences.settings.value.mix.voiceVolume)
        vm.toggleSoundPanel()
        assertFalse(vm.state.value.soundPanelVisible)
        assertEquals(0.4f, soundPreferences.settings.value.mix.voiceVolume)

        vm.toggleSoundPanel()
        vm.setMusicVolume(0.2f)
        vm.onStop()
        assertEquals(0.2f, soundPreferences.settings.value.mix.musicVolume)
    }

    @Test
    fun `los ajustes guardados llegan al audio`() {
        soundPreferences.settings.value = SoundSettings(MixSettings(music = false, voiceVolume = 0.5f), mapOf("2:JBL" to 180))
        val vm = sessionViewModel()
        assertEquals(MixSettings(music = false, voiceVolume = 0.5f), vm.state.value.sound)
        assertEquals(MixSettings(music = false, voiceVolume = 0.5f), sound.mix)
        assertEquals(mapOf("2:JBL" to 180), sound.offsets)
    }
}
