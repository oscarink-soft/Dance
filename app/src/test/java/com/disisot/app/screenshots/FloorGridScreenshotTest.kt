package com.disisot.app.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.floor.FloorPerspective
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.model.Lesson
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
 * Capturas de la cuadrícula del piso: en la vista desde arriba y en perspectiva bajo el
 * instructor (detalle) y bajo su silueta (práctica). El básico adelante y atrás usa pocos
 * cuadros; el lateral, que recorre más piso, usa más.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloorGridScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun lesson(id: String): Lesson = runBlocking { AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson(id) }

    private val forwardBack = lesson("salsa-basico-adelante-atras")
    private val lateral = lesson("salsa-basico-lateral")

    private fun Lesson.timeAt(beat: Double): Long = firstCountMs + (beat * summary.beatMs).toLong()

    private fun capture(name: String, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            DanceTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    @Composable
    private fun Detail(lesson: Lesson, beat: Double) = LessonDetailScreen(
        state = LessonDetailUiState.Content(lesson, position = 1),
        onBack = {},
        onPractice = {},
        onRetry = {},
        animatePreview = false,
        previewTimeMs = lesson.timeAt(beat),
    )

    private fun userPose(lesson: Lesson, frame: PoseFrame, imageWidth: Int, imageHeight: Int): DetectedPose {
        val widthFactor = (lesson.instructor!!.video.width.toFloat() / lesson.instructor!!.video.height) * (imageHeight.toFloat() / imageWidth)
        return DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = imageWidth, imageHeight = imageHeight, timestampMs = 0, inferenceMs = 0,
        )
    }

    @Composable
    private fun Practice(lesson: Lesson, count: Int, floorBeat: Double, imageWidth: Int, imageHeight: Int) {
        val footwork = Footwork(requireNotNull(lesson.floor))
        val frame = lesson.instructor!!.frameAt(lesson.timeAt(maxOf(floorBeat, 0.0)))
        val user = userPose(lesson, frame, imageWidth, imageHeight)
        val placement = GhostAligner(InstructorReference.from(lesson.instructor!!)).run {
            observe(user, 0)
            placement(imageWidth, imageHeight, 0)
        }
        val ghost = placement.place(frame, 0)
        val state = PracticeUiState(
            lessonTitle = lesson.summary.title,
            countsPerCycle = lesson.summary.countsPerCycle,
            stepCounts = lesson.summary.stepCounts,
            video = ReferenceVideoInfo("asset:///${lesson.folder}/${lesson.instructor!!.video.file}", lesson.instructor!!.video.aspectRatio, lesson.instructor!!.video.mirrored),
            footwork = footwork,
            floor = FloorPerspective.of(lesson, footwork),
            camera = CameraStatus.RUNNING,
            detector = DetectorStatus.READY,
            framing = FramingStatus.OK,
            stats = PerformanceStats.EMPTY,
            session = SessionView(phase = SessionPhase.DANCING, count = count, lap = 1),
        )
        PracticeContent(
            state = state,
            pose = { user },
            ghost = { ghost },
            ghostPlacement = { placement },
            floorBeat = { floorBeat },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = 0,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = { modifier -> VideoStandIn(frame, modifier) },
        )
    }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_adelante_atras() = capture("01-detalle-adelante-atras", dark = false) { Detail(forwardBack, beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_lateral() = capture("02-detalle-lateral", dark = false) { Detail(lateral, beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_adelante_atras_oscuro() = capture("03-detalle-adelante-atras-oscuro", dark = true) { Detail(forwardBack, beat = 4.3) }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_adelante() = capture("04-practica-adelante", dark = true) {
        // Cae el 1: el izquierdo adelante.
        Practice(forwardBack, count = 1, floorBeat = 0.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_atras() = capture("05-practica-atras", dark = true) {
        // Cae el 5: el derecho atrás.
        Practice(forwardBack, count = 5, floorBeat = 4.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_lateral() = capture("06-practica-lateral", dark = true) {
        Practice(lateral, count = 1, floorBeat = 0.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = TV)
    fun practica_tv() = capture("07-practica-tv", dark = true) {
        Practice(forwardBack, count = 1, floorBeat = 0.0, imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = TV)
    fun detalle_tv() = capture("08-detalle-tv", dark = false) { Detail(lateral, beat = 0.3) }

    private companion object {
        const val OUTPUT = "../docs/screenshots/cuadricula"
    }
}
