package com.disisot.app.screenshots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingCheck
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.domain.practice.ViewportMapper
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.practice.CameraPermissionScreen
import com.disisot.app.ui.practice.CameraStatus
import com.disisot.app.ui.practice.DetectorStatus
import com.disisot.app.ui.practice.PracticeActions
import com.disisot.app.ui.practice.PracticeContent
import com.disisot.app.ui.practice.PracticeUiState
import com.disisot.app.ui.theme.DanceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.hypot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Capturas del modo espejo (Fase 2). En la JVM no hay cámara: el fondo es una habitación
 * dibujada y la "persona" es un maniquí trazado con la pose de la lección 1. El esqueleto encima
 * es el componente real de la app. Los números del panel de rendimiento son de ejemplo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PracticeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-adelante-atras")
    }

    /** Tiempo 3 de la cuenta: un pie adelantado, la pose más legible. */
    private val frame = lesson.instructor!!.frameAt((lesson.summary.beatMs * 2.5).toLong())

    /** Imagen vertical de la cámara (360×640) con la misma proporción que el video de la lección. */
    private fun portraitPose(scale: Float = 1f, anchorY: Float = 0.5f) = DetectedPose(
        landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * scale, y = anchorY + (it.y - anchorY) * scale) },
        imageWidth = 360, imageHeight = 640, timestampMs = 0, inferenceMs = 0,
    )

    /** Imagen horizontal (640×360): misma altura relativa, más espacio a los lados. */
    private fun landscapePose(): DetectedPose {
        val widthFactor = (720f / 1280f) * (360f / 640f)
        return DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = 640, imageHeight = 360, timestampMs = 0, inferenceMs = 0,
        )
    }

    private val title = lesson.summary.title
    private val sampleStats = PerformanceStats(30f, 29.8f, 6f, 360, 640, 27.4f, 24f, PoseModel.FULL, InferenceDelegate.GPU, autoFallback = false)

    private fun state(framing: FramingStatus, hud: Boolean = false, stats: PerformanceStats = sampleStats) = PracticeUiState(
        lessonTitle = title,
        camera = CameraStatus.RUNNING,
        detector = DetectorStatus.READY,
        framing = framing,
        stats = stats,
        hudVisible = hud,
    )

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { DanceTheme(darkTheme = true) { content() } }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    /** Fase 2: solo el espejo, sin lección cargada (sin silueta, video ni controles de sesión). */
    @Composable
    private fun Mirror(state: PracticeUiState, pose: DetectedPose?, imageWidth: Int, imageHeight: Int) = PracticeContent(
        state = state,
        pose = { pose },
        ghost = { null },
        mirrored = true,
        actions = PracticeActions(),
        camera = { SimulatedCamera(pose, imageWidth, imageHeight) },
        referenceVideo = {},
    )

    @Test
    @Config(qualifiers = PHONE)
    fun permiso_camara() = capture("01-permiso-camara") {
        CameraPermissionScreen(blocked = false, onAllow = {}, onOpenSettings = {}, onBack = {})
    }

    @Test
    @Config(qualifiers = PHONE)
    fun permiso_bloqueado() = capture("02-permiso-bloqueado") {
        CameraPermissionScreen(blocked = true, onAllow = {}, onOpenSettings = {}, onBack = {})
    }

    @Test
    @Config(qualifiers = PHONE)
    fun espejo_listo_con_rendimiento() {
        val pose = portraitPose()
        // La misma lógica de la app confirma que esta pose entra completa en un teléfono vertical.
        val visible = ViewportMapper(360, 640, 412f, 915f, mirrored = false).visibleRegion
        assertEquals(FramingStatus.OK, FramingCheck().evaluate(pose.landmarks, visible))
        capture("03-espejo-listo") { Mirror(state(FramingStatus.OK, hud = true), pose, 360, 640) }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun espejo_alejate() {
        val pose = portraitPose(scale = 1.45f, anchorY = 0.3f)
        val visible = ViewportMapper(360, 640, 412f, 915f, mirrored = false).visibleRegion
        assertEquals(FramingStatus.MOVE_BACK, FramingCheck().evaluate(pose.landmarks, visible))
        capture("04-espejo-alejate") { Mirror(state(FramingStatus.MOVE_BACK), pose, 360, 640) }
    }

    @Test
    @Config(qualifiers = TV)
    fun espejo_tv_cambio_a_lite() {
        val pose = landscapePose()
        assertEquals(FramingStatus.OK, FramingCheck().evaluate(pose.landmarks))
        val stats = PerformanceStats(30f, 30f, 5f, 640, 360, 24.6f, 31f, PoseModel.LITE, InferenceDelegate.CPU, autoFallback = true)
        capture("05-espejo-tv-lite") { Mirror(state(FramingStatus.OK, hud = true, stats = stats), pose, 640, 360) }
    }

    @Test
    @Config(qualifiers = TV)
    fun espejo_tv_sin_persona() = capture("06-espejo-tv-sin-persona") {
        Mirror(state(FramingStatus.NO_PERSON), pose = null, imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun camara_no_disponible() = capture("07-camara-no-disponible") {
        Mirror(state(FramingStatus.NO_PERSON).copy(camera = CameraStatus.UNAVAILABLE), pose = null, imageWidth = 360, imageHeight = 640)
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-2"
    }
}

/**
 * Sustituto de la cámara para las capturas: pared, piso y ventana, con el mismo recorte y espejo
 * que la vista previa real, y un maniquí con la pose dada.
 */
@Composable
internal fun SimulatedCamera(pose: DetectedPose?, imageWidth: Int, imageHeight: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val map = ViewportMapper(imageWidth, imageHeight, size.width, size.height, mirrored = true)
        fun at(x: Float, y: Float) = map.toView(x, y).let { Offset(it.x, it.y) }

        val floorY = at(0f, 0.80f).y
        drawRect(Brush.verticalGradient(listOf(Color(0xFF424B50), Color(0xFF2E3539)), endY = floorY), size = Size(size.width, floorY))
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF5A4E44), Color(0xFF3E352E)), startY = floorY, endY = size.height),
            topLeft = Offset(0f, floorY),
            size = Size(size.width, size.height - floorY),
        )
        drawLine(Color(0xFF23292C), Offset(0f, floorY), Offset(size.width, floorY), strokeWidth = 6f)
        // Ventana a un lado (en coordenadas de la imagen, así se recorta y espeja como la cámara).
        val a = at(0.06f, 0.16f)
        val b = at(0.24f, 0.52f)
        drawRect(Color(0xFF6F7D84), topLeft = Offset(minOf(a.x, b.x), a.y), size = Size(kotlin.math.abs(b.x - a.x), b.y - a.y))

        if (pose == null) return@Canvas
        fun p(l: PoseLandmark): Offset = pose[l].let { at(it.x, it.y) }
        val shoulderWidth = hypot(p(PoseLandmark.LEFT_SHOULDER).x - p(PoseLandmark.RIGHT_SHOULDER).x, p(PoseLandmark.LEFT_SHOULDER).y - p(PoseLandmark.RIGHT_SHOULDER).y)
        val skin = Color(0xFFB98868)
        val shirt = Color(0xFF7A8E9A)
        val pants = Color(0xFF2B333B)

        fun limb(color: Color, width: Float, vararg joints: PoseLandmark) {
            joints.toList().zipWithNext().forEach { (from, to) -> drawLine(color, p(from), p(to), strokeWidth = width, cap = StrokeCap.Round) }
        }
        limb(pants, shoulderWidth * 0.36f, PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE)
        limb(pants, shoulderWidth * 0.36f, PoseLandmark.RIGHT_HIP, PoseLandmark.RIGHT_KNEE, PoseLandmark.RIGHT_ANKLE)
        limb(Color(0xFF1C1F22), shoulderWidth * 0.22f, PoseLandmark.LEFT_ANKLE, PoseLandmark.LEFT_FOOT_INDEX)
        limb(Color(0xFF1C1F22), shoulderWidth * 0.22f, PoseLandmark.RIGHT_ANKLE, PoseLandmark.RIGHT_FOOT_INDEX)
        val torso = Path().apply {
            moveTo(p(PoseLandmark.LEFT_SHOULDER).x, p(PoseLandmark.LEFT_SHOULDER).y)
            lineTo(p(PoseLandmark.RIGHT_SHOULDER).x, p(PoseLandmark.RIGHT_SHOULDER).y)
            lineTo(p(PoseLandmark.RIGHT_HIP).x, p(PoseLandmark.RIGHT_HIP).y)
            lineTo(p(PoseLandmark.LEFT_HIP).x, p(PoseLandmark.LEFT_HIP).y)
            close()
        }
        drawPath(torso, shirt)
        drawPath(torso, shirt, style = androidx.compose.ui.graphics.drawscope.Stroke(shoulderWidth * 0.3f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        limb(shirt, shoulderWidth * 0.26f, PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW)
        limb(shirt, shoulderWidth * 0.26f, PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW)
        limb(skin, shoulderWidth * 0.2f, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST)
        limb(skin, shoulderWidth * 0.2f, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)
        val neckTop = Offset(p(PoseLandmark.NOSE).x, p(PoseLandmark.NOSE).y)
        val neckBase = Offset((p(PoseLandmark.LEFT_SHOULDER).x + p(PoseLandmark.RIGHT_SHOULDER).x) / 2, (p(PoseLandmark.LEFT_SHOULDER).y + p(PoseLandmark.RIGHT_SHOULDER).y) / 2)
        drawLine(skin, neckTop, neckBase, strokeWidth = shoulderWidth * 0.2f)
        val ears = hypot(p(PoseLandmark.LEFT_EAR).x - p(PoseLandmark.RIGHT_EAR).x, p(PoseLandmark.LEFT_EAR).y - p(PoseLandmark.RIGHT_EAR).y)
        val headCenter = Offset((p(PoseLandmark.LEFT_EAR).x + p(PoseLandmark.RIGHT_EAR).x + p(PoseLandmark.NOSE).x) / 3, (p(PoseLandmark.LEFT_EAR).y + p(PoseLandmark.RIGHT_EAR).y + p(PoseLandmark.NOSE).y) / 3)
        drawCircle(Color(0xFF2A211C), radius = ears * 0.62f, center = headCenter - Offset(0f, ears * 0.1f))
        drawCircle(skin, radius = ears * 0.55f, center = headCenter + Offset(0f, ears * 0.05f))
    }
}

