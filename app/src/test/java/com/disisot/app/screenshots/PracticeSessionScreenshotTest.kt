package com.disisot.app.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.GhostAligner
import com.disisot.app.domain.practice.InstructorReference
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.components.PoseFigure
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
 * Capturas de la sesión de práctica (Fase 3). Como en la Fase 2, la cámara es una habitación
 * dibujada con un maniquí. La silueta del instructor la coloca el [GhostAligner] real sobre el
 * maniquí. El video (que en la JVM no se reproduce) se sustituye por la figura del instructor en
 * el mismo recuadro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PracticeSessionScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson = runBlocking {
        // El básico lateral: el paso se ve de frente, así la silueta se separa del cuerpo al moverse.
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-lateral")
    }
    private val beatMs = lesson.summary.beatMs

    /** Pose del instructor a la mitad del tiempo [count] (1..8). */
    private fun frameAtCount(count: Double): PoseFrame = lesson.instructor!!.frameAt(((count - 0.5) * beatMs).toLong())

    /** El usuario como la pose de la lección en una imagen de cámara del tamaño dado. */
    private fun userPose(frame: PoseFrame, imageWidth: Int, imageHeight: Int): DetectedPose {
        // Misma altura relativa que en el video vertical; en horizontal el cuerpo ocupa menos ancho.
        val widthFactor = (lesson.instructor!!.video.width.toFloat() / lesson.instructor!!.video.height) * (imageHeight.toFloat() / imageWidth)
        return DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = imageWidth, imageHeight = imageHeight, timestampMs = 0, inferenceMs = 0,
        )
    }

    /** Silueta del instructor colocada sobre [user] (o al centro, si no hay nadie). */
    private fun ghost(frame: PoseFrame, user: DetectedPose?, imageWidth: Int, imageHeight: Int): DetectedPose {
        val aligner = GhostAligner(InstructorReference.from(lesson.instructor!!))
        user?.let { aligner.observe(it, nowMs = 0) }
        return aligner.place(frame, imageWidth, imageHeight, nowMs = 0)
    }

    private fun state(
        phase: SessionPhase,
        count: Int? = null,
        framing: FramingStatus = FramingStatus.OK,
        lap: Int = 0,
        speed: Float = 1f,
        loop: Boolean = false,
        interrupted: Boolean = false,
    ) = PracticeUiState(
        lessonTitle = lesson.summary.title,
        countsPerCycle = lesson.summary.countsPerCycle,
        stepCounts = lesson.summary.stepCounts,
        video = ReferenceVideoInfo("asset:///${lesson.folder}/${lesson.instructor!!.video.file}", lesson.instructor!!.video.aspectRatio, lesson.instructor!!.video.mirrored),
        camera = CameraStatus.RUNNING,
        detector = DetectorStatus.READY,
        framing = framing,
        stats = PerformanceStats.EMPTY,
        session = SessionView(phase = phase, count = count, lap = lap, interrupted = interrupted, speed = speed, loop = loop),
    )

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { DanceTheme(darkTheme = true) { content() } }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    /**
     * [userCount]: tiempo de la pose del maniquí (null = nadie). [ghostCount]: tiempo de la
     * silueta; un poco por delante del usuario, como pasa al seguir a alguien.
     */
    @Composable
    private fun Session(
        state: PracticeUiState,
        userCount: Double?,
        ghostCount: Double,
        imageWidth: Int,
        imageHeight: Int,
        controlsTimeoutMs: Long? = null,
    ) {
        val user = userCount?.let { userPose(frameAtCount(it), imageWidth, imageHeight) }
        val ghostFrame = frameAtCount(ghostCount)
        val ghost = ghost(ghostFrame, user, imageWidth, imageHeight)
        PracticeContent(
            state = state,
            pose = { user },
            ghost = { ghost },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = controlsTimeoutMs,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = { modifier -> VideoStandIn(ghostFrame, modifier) },
        )
    }

    @Test
    @Config(qualifiers = PHONE)
    fun espera_listo() = capture("01-espera-listo") {
        Session(state(SessionPhase.WAITING), userCount = 0.5, ghostCount = 0.5, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun entrada() = capture("02-entrada-cinco-seis-siete-ocho") {
        Session(state(SessionPhase.COUNT_IN, count = 6), userCount = 0.5, ghostCount = 0.5, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun bailando() = capture("03-bailando") {
        Session(
            state(SessionPhase.DANCING, count = 2, lap = 1),
            userCount = 0.9, ghostCount = 1.8, imageWidth = 360, imageHeight = 640,
            controlsTimeoutMs = 0,
        )
    }

    @Test
    @Config(qualifiers = PHONE)
    fun bailando_con_controles() = capture("04-bailando-controles") {
        Session(
            state(SessionPhase.DANCING, count = 4, lap = 2, speed = 0.75f, loop = true),
            userCount = 3.7, ghostCount = 4.0, imageWidth = 360, imageHeight = 640,
        )
    }

    @Test
    @Config(qualifiers = TV)
    fun tv_bailando() = capture("05-tv-bailando") {
        Session(
            state(SessionPhase.DANCING, count = 6, lap = 0),
            userCount = 4.9, ghostCount = 5.8, imageWidth = 640, imageHeight = 360,
            controlsTimeoutMs = 0,
        )
    }

    @Test
    @Config(qualifiers = TV)
    fun tv_entrada_con_controles() = capture("06-tv-entrada-controles") {
        Session(state(SessionPhase.COUNT_IN, count = 8, speed = 0.5f), userCount = 0.5, ghostCount = 0.5, imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun pausa_automatica() = capture("07-pausa-automatica") {
        Session(
            state(SessionPhase.WAITING, framing = FramingStatus.NO_PERSON, lap = 1, interrupted = true),
            userCount = null, ghostCount = 0.5, imageWidth = 360, imageHeight = 640,
        )
    }

    @Test
    @Config(qualifiers = PHONE)
    fun pausa_manual() = capture("08-pausa-manual") {
        Session(state(SessionPhase.PAUSED, lap = 1), userCount = 0.5, ghostCount = 0.5, imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun terminaste() = capture("09-terminaste") {
        Session(state(SessionPhase.FINISHED, lap = 3, speed = 0.75f), userCount = 0.5, ghostCount = 0.5, imageWidth = 360, imageHeight = 640)
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-3"
    }
}

/** En lugar del video: la figura del instructor sobre un fondo de estudio, espejada como el video. */
@Composable
internal fun VideoStandIn(frame: PoseFrame, modifier: Modifier) {
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF5B6166), Color(0xFF3A3F43))))) {
        PoseFigure(
            frame = frame,
            color = Color(0xFFE9E1D6),
            strokeWidth = 4.dp,
            mirrored = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
        )
    }
}
