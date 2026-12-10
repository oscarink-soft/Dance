package com.disisot.app.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.audio.AudioOutput
import com.disisot.app.audio.MixSettings
import com.disisot.app.audio.OutputKind
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.settings.SoundSettings
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.GhostAligner
import com.disisot.app.domain.practice.InstructorReference
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.practice.CameraStatus
import com.disisot.app.ui.practice.DetectorStatus
import com.disisot.app.ui.practice.PracticeActions
import com.disisot.app.ui.practice.PracticeContent
import com.disisot.app.ui.practice.PracticeUiState
import com.disisot.app.ui.practice.ReferenceVideoInfo
import com.disisot.app.ui.practice.SessionView
import com.disisot.app.ui.settings.SettingsScreen
import com.disisot.app.ui.sound.SoundSyncScreen
import com.disisot.app.ui.sound.SoundSyncUiState
import com.disisot.app.ui.sound.SyncStep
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
 * Capturas del sonido: el panel Sonido de la práctica, la sección Sonido de Ajustes y la
 * pantalla "Sincronizar el sonido" en sus pasos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoundScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val lesson: Lesson = runBlocking {
        AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-adelante-atras")
    }

    private val bluetooth = AudioOutput(OutputKind.BLUETOOTH, "JBL Flip 5")
    private val hdmi = AudioOutput(OutputKind.HDMI, "")
    private val phone = AudioOutput(OutputKind.PHONE_SPEAKER, "")

    private fun capture(name: String, dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            DanceTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    @Composable
    private fun Practice(sound: MixSettings, imageWidth: Int, imageHeight: Int) {
        val frame = lesson.instructor!!.frameAt(lesson.firstCountMs + (2.6 * lesson.summary.beatMs).toLong())
        val widthFactor = (lesson.instructor!!.video.width.toFloat() / lesson.instructor!!.video.height) * (imageHeight.toFloat() / imageWidth)
        val user = DetectedPose(
            landmarks = frame.landmarks.map { it.copy(x = 0.5f + (it.x - 0.5f) * widthFactor) },
            imageWidth = imageWidth, imageHeight = imageHeight, timestampMs = 0, inferenceMs = 0,
        )
        val ghost = GhostAligner(InstructorReference.from(lesson.instructor!!)).run {
            observe(user, 0)
            place(frame, imageWidth, imageHeight, 0)
        }
        PracticeContent(
            state = PracticeUiState(
                lessonTitle = lesson.summary.title,
                countsPerCycle = lesson.summary.countsPerCycle,
                stepCounts = lesson.summary.stepCounts,
                video = ReferenceVideoInfo("asset:///${lesson.folder}/${lesson.instructor!!.video.file}", lesson.instructor!!.video.aspectRatio, lesson.instructor!!.video.mirrored),
                // Las lecciones incluidas tienen vista desde arriba: también está el botón Pasos (oculto aquí).
                footwork = Footwork(requireNotNull(lesson.floor)),
                floorVisible = false,
                camera = CameraStatus.RUNNING,
                detector = DetectorStatus.READY,
                framing = FramingStatus.OK,
                stats = PerformanceStats.EMPTY,
                session = SessionView(phase = SessionPhase.DANCING, count = 3, lap = 1),
                sound = sound,
                soundPanelVisible = true,
            ),
            pose = { user },
            ghost = { ghost },
            mirrored = true,
            actions = PracticeActions(),
            controlsTimeoutMs = null,
            camera = { SimulatedCamera(user, imageWidth, imageHeight) },
            referenceVideo = { modifier -> VideoStandIn(frame, modifier) },
        )
    }

    private val savedSound = SoundSettings(
        mix = MixSettings(music = true, voice = true, musicVolume = 0.7f, voiceVolume = 1f),
        latencyOffsets = mapOf(phone.key to 60, bluetooth.key to 180, hdmi.key to 120),
    )

    @Composable
    private fun Settings(sound: SoundSettings, dark: Boolean) = SettingsScreen(
        themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
        onThemeChange = {},
        onBack = {},
        sound = sound,
        versionName = "0.6.0",
    )

    @Composable
    private fun Sync(state: SoundSyncUiState, flashTimeMs: Long? = null) = SoundSyncScreen(
        state = state,
        onBack = {},
        onBegin = {},
        onTap = {},
        onAdjust = {},
        flashTimeMs = flashTimeMs,
    )

    @Test
    @Config(qualifiers = PHONE)
    fun panel_sonido() = capture("01-panel-sonido", dark = true) {
        Practice(MixSettings(musicVolume = 0.8f, voiceVolume = 0.6f), imageWidth = 360, imageHeight = 640)
    }

    @Test
    @Config(qualifiers = TV)
    fun panel_sonido_tv() = capture("02-panel-sonido-tv", dark = true) {
        Practice(MixSettings(musicVolume = 0.7f, voice = false), imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    fun panel_sonido_horizontal() = capture("12-panel-sonido-horizontal", dark = true) {
        Practice(MixSettings(musicVolume = 0.8f, voiceVolume = 0.6f), imageWidth = 640, imageHeight = 360)
    }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun ajustes_sonido() = capture("03-ajustes-sonido", dark = false) { Settings(savedSound, dark = false) }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun ajustes_sonido_oscuro() = capture("04-ajustes-sonido-oscuro", dark = true) {
        Settings(savedSound.copy(mix = savedSound.mix.copy(voice = false)), dark = true)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sincronizar_inicio() = capture("05-sincronizar-inicio", dark = false) {
        Sync(SoundSyncUiState(step = SyncStep.INTRO, output = bluetooth, offsetMs = 0))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sincronizar_midiendo() = capture("06-sincronizar-midiendo", dark = false) {
        Sync(SoundSyncUiState(step = SyncStep.LISTENING, output = bluetooth, taps = 9))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sincronizar_resultado() = capture("07-sincronizar-resultado", dark = false) {
        Sync(SoundSyncUiState(step = SyncStep.RESULT, output = bluetooth, offsetMs = 180, firstBeatMs = 0), flashTimeMs = 1_640)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sincronizar_resultado_oscuro() = capture("08-sincronizar-resultado-oscuro", dark = true) {
        Sync(SoundSyncUiState(step = SyncStep.RESULT, output = phone, offsetMs = 60, firstBeatMs = 0), flashTimeMs = 400)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sincronizar_disparejo() = capture("09-sincronizar-disparejo", dark = false) {
        Sync(SoundSyncUiState(step = SyncStep.UNEVEN, output = bluetooth))
    }

    @Test
    @Config(qualifiers = TV)
    fun sincronizar_tv() = capture("10-sincronizar-tv", dark = true) {
        Sync(SoundSyncUiState(step = SyncStep.RESULT, output = hdmi, offsetMs = 120, firstBeatMs = 0), flashTimeMs = 810)
    }

    @Test
    @Config(qualifiers = TV)
    fun sincronizar_midiendo_tv() = capture("11-sincronizar-midiendo-tv", dark = true) {
        Sync(SoundSyncUiState(step = SyncStep.LISTENING, output = hdmi, taps = 4))
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/sonido"

        /** Teléfono acostado: lo más bajo en que debe caber el panel. */
        const val PHONE_LANDSCAPE = "es-rMX-w915dp-h412dp-land-xhdpi"
    }
}
