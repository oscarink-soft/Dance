package com.disisot.app.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.GhostAligner
import com.disisot.app.domain.practice.InstructorReference
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.scoring.FeedbackSmoother
import com.disisot.app.domain.scoring.JointAngles
import com.disisot.app.domain.scoring.PoseComparer
import com.disisot.app.domain.scoring.PracticeScore
import com.disisot.app.domain.scoring.SegmentMatches
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.practice.CameraStatus
import com.disisot.app.ui.practice.DetectorStatus
import com.disisot.app.ui.practice.PracticeActions
import com.disisot.app.ui.practice.PracticeContent
import com.disisot.app.ui.practice.PracticeUiState
import com.disisot.app.ui.practice.ReferenceVideoInfo
import com.disisot.app.ui.practice.SessionView
import com.disisot.app.ui.theme.DanceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Capturas de la Fase 4. El maniquí hace el paso con el brazo izquierdo caído y el antebrazo
 * derecho algo girado; los colores los calcula la comparación real de la app contra la lección.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PracticeScoreScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-lateral")
    }
    private val lessonTimeMs = (lesson.summary.beatMs * 1.5).toLong() // tiempo 2
    private val instructor: PoseFrame = lesson.instructor!!.frameAt(lessonTimeMs)

    /** La pose del instructor en la cámara, con dos errores típicos de principiante. */
    private fun userWithMistakes(imageWidth: Int, imageHeight: Int): DetectedPose {
        val k = (lesson.instructor!!.video.width.toFloat() / lesson.instructor!!.video.height) * (imageHeight.toFloat() / imageWidth)
        var points = instructor.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * k) }
        fun set(l: PoseLandmark, value: Landmark) {
            points = points.mapIndexed { i, p -> if (i == l.ordinal) value else p }
        }
        fun rotate(point: PoseLandmark, around: PoseLandmark, degrees: Double) {
            val c = points[around.ordinal]
            val p = points[point.ordinal]
            val dx = (p.x - c.x) * imageWidth
            val dy = (p.y - c.y) * imageHeight
            val r = Math.toRadians(degrees)
            set(point, p.copy(x = c.x + ((dx * cos(r) - dy * sin(r)) / imageWidth).toFloat(), y = c.y + ((dx * sin(r) + dy * cos(r)) / imageHeight).toFloat()))
        }
        // Brazo izquierdo caído junto al cuerpo (en vez de abierto a la altura del pecho).
        val shoulder = points[PoseLandmark.LEFT_SHOULDER.ordinal]
        val torso = points[PoseLandmark.LEFT_HIP.ordinal].y - shoulder.y
        set(PoseLandmark.LEFT_ELBOW, shoulder.copy(x = shoulder.x + 0.015f * k * 2, y = shoulder.y + torso * 0.55f))
        set(PoseLandmark.LEFT_WRIST, shoulder.copy(x = shoulder.x + 0.02f * k * 2, y = shoulder.y + torso * 1.05f))
        // Antebrazo derecho girado unos 30°.
        rotate(PoseLandmark.RIGHT_WRIST, PoseLandmark.RIGHT_ELBOW, 30.0)
        return DetectedPose(points, imageWidth, imageHeight, timestampMs = 0, inferenceMs = 0)
    }

    private fun feedback(user: DetectedPose): SegmentMatches {
        val comparison = PoseComparer.forInstructor(lesson.instructor!!).compare(
            JointAngles.measure(user.landmarks, user.imageWidth.toFloat(), user.imageHeight.toFloat()),
            lessonTimeMs,
            speed = 1f,
        )!!
        return FeedbackSmoother().apply { update(comparison, 0) }.matches(0)
    }

    private fun state(phase: SessionPhase, score: PracticeScore? = null, speed: Float = 1f, loop: Boolean = false, lowLight: Boolean = false) =
        PracticeUiState(
            lessonTitle = lesson.summary.title,
            countsPerCycle = lesson.summary.countsPerCycle,
            stepCounts = lesson.summary.stepCounts,
            video = ReferenceVideoInfo("asset:///${lesson.folder}/${lesson.instructor!!.video.file}", lesson.instructor!!.video.aspectRatio, lesson.instructor!!.video.mirrored),
            camera = CameraStatus.RUNNING,
            detector = DetectorStatus.READY,
            framing = FramingStatus.OK,
            stats = PerformanceStats.EMPTY,
            lowLight = lowLight,
            session = SessionView(phase = phase, count = 2, lap = if (phase == SessionPhase.DANCING) 1 else 3, speed = speed, loop = loop, score = score),
        )

    @Composable
    private fun Screen(state: PracticeUiState, imageWidth: Int, imageHeight: Int, colors: Boolean) {
        val user = userWithMistakes(imageWidth, imageHeight)
        val ghost = GhostAligner(InstructorReference.from(lesson.instructor!!)).run {
            observe(user, 0)
            place(instructor, imageWidth, imageHeight, 0)
        }
        val matches = if (colors) feedback(user) else null
        PracticeContent(
            state = state,
            pose = { user },
            ghost = { ghost },
            feedback = { matches },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = 0,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = { modifier -> VideoStandIn(instructor, modifier) },
        )
    }

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { DanceTheme(darkTheme = true) { content() } }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun colores_bailando() = capture("01-colores-bailando") {
        Screen(state(SessionPhase.DANCING), 360, 640, colors = true)
    }

    @Test
    @Config(qualifiers = TV)
    fun colores_tv() = capture("02-colores-tv") {
        Screen(state(SessionPhase.DANCING), 640, 360, colors = true)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun puntaje_final() = capture("03-puntaje-final") {
        Screen(state(SessionPhase.FINISHED, PracticeScore(overall = 74, posture = 86, arms = 62), speed = 0.75f), 360, 640, colors = false)
    }

    @Test
    @Config(qualifiers = TV)
    fun puntaje_final_tv() = capture("04-puntaje-final-tv") {
        Screen(state(SessionPhase.FINISHED, PracticeScore(overall = 93, posture = 95, arms = 91), speed = 0.75f), 640, 360, colors = false)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun pausa_con_puntaje() = capture("05-pausa-con-puntaje") {
        Screen(state(SessionPhase.PAUSED, PracticeScore(overall = 68, posture = 79, arms = 57), loop = true), 360, 640, colors = false)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun poca_luz() = capture("06-poca-luz") {
        Screen(state(SessionPhase.WAITING, lowLight = true), 360, 640, colors = false)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sin_puntaje() = capture("07-sin-puntaje") {
        Screen(state(SessionPhase.FINISHED, score = null), 360, 640, colors = false)
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-4"
    }
}
