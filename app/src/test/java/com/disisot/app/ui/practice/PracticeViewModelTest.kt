package com.disisot.app.ui.practice

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.data.lesson.LessonCatalog
import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.domain.practice.standingPose
import com.disisot.app.pose.PoseDetector
import com.disisot.app.testing.FakeLessonRepository
import com.disisot.app.testing.MainDispatcherRule
import com.disisot.app.testing.lessonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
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

    private val lesson = LessonParser().parseLesson(lessonJson(id = "uno"), "lessons/uno")
    private val repository = FakeLessonRepository(
        catalogResult = Result.success(LessonCatalog(listOf(lesson.summary))),
        lessons = mapOf("uno" to lesson),
    )
    private val detector = FakePoseDetector()
    private val logs = mutableListOf<String>()
    private var now = 0L
    private val frame = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun newViewModel() = PracticeViewModel(
        lessonId = "uno",
        repository = repository,
        detector = detector,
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
}
