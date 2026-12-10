package com.disisot.app.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.GhostAligner
import com.disisot.app.domain.practice.InstructorReference
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.lessondetail.LessonDetailScreen
import com.disisot.app.ui.lessondetail.LessonDetailUiState
import com.disisot.app.ui.practice.CameraStatus
import com.disisot.app.ui.practice.DetectorStatus
import com.disisot.app.ui.practice.PracticeActions
import com.disisot.app.ui.practice.PracticeContent
import com.disisot.app.ui.practice.PracticeUiState
import com.disisot.app.ui.practice.ReferenceVideoInfo
import com.disisot.app.ui.practice.SessionView
import com.disisot.app.ui.theme.DanceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Capturas de la vista desde arriba con el básico adelante y atrás, el paso en el que la vista
 * de frente menos deja ver la profundidad: en el detalle de la lección y durante la práctica.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloorScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-adelante-atras")
    }
    private val beatMs = lesson.summary.beatMs
    private val footwork = Footwork(requireNotNull(lesson.floor))

    /** Milisegundo de la lección en el tiempo [beat] (0 = cae el 1). */
    private fun timeAt(beat: Double): Long = lesson.firstCountMs + (beat * beatMs).toLong()

    private fun capture(name: String, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            DanceTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    @Composable
    private fun Detail(beat: Double) = LessonDetailScreen(
        state = LessonDetailUiState.Content(lesson, position = 1),
        onBack = {},
        onPractice = {},
        onRetry = {},
        animatePreview = false,
        previewTimeMs = timeAt(beat),
    )

    /** El maniquí hace la pose del instructor en [frame], en una cámara del tamaño dado. */
    private fun userPose(frame: PoseFrame, imageWidth: Int, imageHeight: Int): DetectedPose {
        val widthFactor = (lesson.instructor!!.video.width.toFloat() / lesson.instructor!!.video.height) * (imageHeight.toFloat() / imageWidth)
        return DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = imageWidth, imageHeight = imageHeight, timestampMs = 0, inferenceMs = 0,
        )
    }

    @Composable
    private fun Practice(phase: SessionPhase, count: Int, floorBeat: Double, imageWidth: Int, imageHeight: Int) {
        val frame = lesson.instructor!!.frameAt(timeAt(maxOf(floorBeat, 0.0)))
        val user = userPose(frame, imageWidth, imageHeight)
        val ghost = GhostAligner(InstructorReference.from(lesson.instructor!!)).run {
            observe(user, 0)
            place(frame, imageWidth, imageHeight, 0)
        }
        val state = PracticeUiState(
            lessonTitle = lesson.summary.title,
            countsPerCycle = lesson.summary.countsPerCycle,
            stepCounts = lesson.summary.stepCounts,
            video = ReferenceVideoInfo("asset:///${lesson.folder}/${lesson.instructor!!.video.file}", lesson.instructor!!.video.aspectRatio, lesson.instructor!!.video.mirrored),
            footwork = footwork,
            camera = CameraStatus.RUNNING,
            detector = DetectorStatus.READY,
            framing = FramingStatus.OK,
            stats = PerformanceStats.EMPTY,
            session = SessionView(phase = phase, count = count, lap = 1),
        )
        PracticeContent(
            state = state,
            pose = { user },
            ghost = { ghost },
            floorBeat = { floorBeat },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = if (phase == SessionPhase.COUNT_IN) null else 0,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = { modifier -> VideoStandIn(frame, modifier) },
        )
    }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_claro() = capture("08-vista-superior-detalle", dark = false) { Detail(beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_oscuro() = capture("09-vista-superior-detalle-oscuro", dark = true) { Detail(beat = 4.3) }

    @Test
    @Config(qualifiers = TV)
    fun detalle_tv() = capture("10-vista-superior-detalle-tv", dark = false) { Detail(beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_entrada() = capture("11-vista-superior-entrada", dark = true) {
        // Durante el 5, 6, 7: pies juntos y el 1 marcado como siguiente paso.
        Practice(SessionPhase.COUNT_IN, count = 6, floorBeat = -1.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_bailando() = capture("12-vista-superior-bailando", dark = true) {
        // Cae el 5: el derecho atrás lleva el peso; el siguiente es el cambio de peso del 6.
        Practice(SessionPhase.DANCING, count = 5, floorBeat = 4.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = TV)
    fun practica_tv() = capture("13-vista-superior-tv", dark = true) {
        // A mitad del 8: el izquierdo va hacia adelante para caer en el 1.
        Practice(SessionPhase.DANCING, count = 8, floorBeat = 7.5, imageWidth = 640, imageHeight = 360)
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-4"
    }
}
