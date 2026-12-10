package com.disisot.app.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.testing.stepsOnlyJson
import com.disisot.app.ui.lessondetail.LessonDetailScreen
import com.disisot.app.ui.lessondetail.LessonDetailUiState
import com.disisot.app.ui.practice.CameraStatus
import com.disisot.app.ui.practice.DetectorStatus
import com.disisot.app.ui.practice.PracticeActions
import com.disisot.app.ui.practice.PracticeContent
import com.disisot.app.ui.practice.PracticeUiState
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
 * Capturas del modo "solo pasos": una coreografía de la comunidad, sin instructor. El detalle usa
 * la vista desde arriba como vista previa y la práctica la muestra en grande, sin silueta ni
 * puntaje.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StepsOnlyScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson = LessonParser().parseLesson(stepsOnlyJson(), "comunidad/c-basico")
    private val footwork = Footwork(requireNotNull(lesson.floor))
    private val beatMs = lesson.summary.beatMs

    /** Para el maniquí que hace de usuario: las poses de la lección incluida con el mismo paso. */
    private val instructor = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-adelante-atras")
    }.let { requireNotNull(it.instructor) to it.summary.beatMs }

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
        previewTimeMs = (beat * beatMs).toLong(),
    )

    /** El usuario a la mitad del tiempo [beat], con una cámara del tamaño dado. */
    private fun userPose(beat: Double, imageWidth: Int, imageHeight: Int): DetectedPose {
        val (reference, referenceBeatMs) = instructor
        val frame = reference.frameAt((beat * referenceBeatMs).toLong())
        val widthFactor = (reference.video.width.toFloat() / reference.video.height) * (imageHeight.toFloat() / imageWidth)
        return DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = imageWidth, imageHeight = imageHeight, timestampMs = 0, inferenceMs = 0,
        )
    }

    @Composable
    private fun Practice(session: SessionView, floorBeat: Double, imageWidth: Int, imageHeight: Int) {
        val user = userPose(maxOf(floorBeat, 0.0), imageWidth, imageHeight)
        val state = PracticeUiState(
            lessonTitle = lesson.summary.title,
            countsPerCycle = lesson.summary.countsPerCycle,
            stepCounts = lesson.summary.stepCounts,
            stepsOnly = true,
            footwork = footwork,
            camera = CameraStatus.RUNNING,
            detector = DetectorStatus.READY,
            framing = FramingStatus.OK,
            stats = PerformanceStats.EMPTY,
            session = session,
        )
        PracticeContent(
            state = state,
            pose = { user },
            ghost = { null },
            floorBeat = { floorBeat },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = if (session.phase == SessionPhase.DANCING) 0 else null,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = {},
        )
    }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_claro() = capture("01-solo-pasos-detalle", dark = false) { Detail(beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_oscuro() = capture("02-solo-pasos-detalle-oscuro", dark = true) { Detail(beat = 4.3) }

    @Test
    @Config(qualifiers = TV)
    fun detalle_tv() = capture("03-solo-pasos-detalle-tv", dark = false) { Detail(beat = 0.3) }

    @Test
    @Config(qualifiers = PHONE)
    fun practica() = capture("04-solo-pasos-practica", dark = true) {
        // Cae el 5: el derecho atrás lleva el peso.
        Practice(SessionView(phase = SessionPhase.DANCING, count = 5, lap = 2), floorBeat = 4.0, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = TV)
    fun practica_tv() = capture("05-solo-pasos-practica-tv", dark = true) {
        // A mitad del 8: el izquierdo va hacia adelante para caer en el 1.
        Practice(SessionView(phase = SessionPhase.DANCING, count = 8, lap = 1), floorBeat = 7.5, imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun terminado() = capture("06-solo-pasos-terminado", dark = true) {
        Practice(SessionView(phase = SessionPhase.FINISHED, lap = 4), floorBeat = 0.0, imageWidth = 360, imageHeight = 640)
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-7"
    }
}
