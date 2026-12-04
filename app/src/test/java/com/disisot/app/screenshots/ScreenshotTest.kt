package com.disisot.app.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.domain.model.Lesson
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import com.disisot.app.ui.lessondetail.LessonDetailScreen
import com.disisot.app.ui.lessondetail.LessonDetailUiState
import com.disisot.app.ui.lessons.LessonListScreen
import com.disisot.app.ui.lessons.LessonListUiState
import com.disisot.app.ui.practice.PracticeScreen
import com.disisot.app.ui.settings.SettingsScreen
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
 * Capturas de las pantallas de la Fase 1 con las lecciones reales de assets.
 * Se generan con `./gradlew recordRoborazziDebug` en docs/screenshots/fase-1/.
 * `./gradlew testDebugUnitTest` las dibuja igual (sin guardar) para detectar fallos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository = AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS))
    private val catalog = runBlocking { repository.catalog() }
    private val lesson: Lesson = runBlocking { repository.lesson(catalog.lessons.first().id) }

    private fun capture(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            DanceTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    content()
                }
            }
        }
        compose.onRoot().captureRoboImage("$OUTPUT/$name.png")
    }

    @Composable
    private fun ListScreen() = LessonListScreen(
        state = LessonListUiState.Content(catalog.lessons),
        onOpenLesson = {},
        onOpenSettings = {},
        onRetry = {},
    )

    @Composable
    private fun DetailScreen() = LessonDetailScreen(
        state = LessonDetailUiState.Content(lesson, position = 1),
        onBack = {},
        onPractice = {},
        onRetry = {},
        animatePreview = false,
        previewTimeMs = 0L,
    )

    @Test
    @Config(qualifiers = PHONE)
    fun lista_claro() = capture("01-lista-claro") { ListScreen() }

    @Test
    @Config(qualifiers = PHONE)
    fun lista_oscuro() = capture("02-lista-oscuro", dark = true) { ListScreen() }

    @Test
    @Config(qualifiers = PHONE)
    fun detalle_claro() = capture("03-detalle-claro") { DetailScreen() }

    @Test
    @Config(qualifiers = PHONE_TALL)
    fun detalle_claro_completo() = capture("04-detalle-claro-completo") { DetailScreen() }

    @Test
    @Config(qualifiers = PHONE)
    fun detalle_oscuro() = capture("05-detalle-oscuro", dark = true) { DetailScreen() }

    @Test
    @Config(qualifiers = TV)
    fun lista_tv_claro() = capture("06-lista-tv-claro") { ListScreen() }

    @Test
    @Config(qualifiers = TV)
    fun detalle_tv_oscuro() = capture("07-detalle-tv-oscuro", dark = true) { DetailScreen() }

    @Test
    @Config(qualifiers = PHONE)
    fun ajustes_claro() = capture("08-ajustes-claro") {
        SettingsScreen(themeMode = ThemeMode.LIGHT, onThemeChange = {}, onBack = {}, versionName = "0.1.0")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun ajustes_oscuro() = capture("09-ajustes-oscuro", dark = true) {
        SettingsScreen(themeMode = ThemeMode.DARK, onThemeChange = {}, onBack = {}, versionName = "0.1.0")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun practica_provisional() = capture("10-practica-provisional") {
        PracticeScreen(lessonId = lesson.id, onBack = {})
    }

    private companion object {
        const val OUTPUT = "../docs/screenshots/fase-1"

        /** Teléfono en vertical (412 × 915 dp), a 2× para que se vea nítido. */
        const val PHONE = "es-rMX-w412dp-h915dp-port-xhdpi"

        /** Mismo ancho, más alto, para ver la pantalla de detalle completa sin desplazar. */
        const val PHONE_TALL = "es-rMX-w412dp-h1700dp-port-xhdpi"

        /** Televisor 1080p transmitido desde el teléfono (960 × 540 dp a 2×). */
        const val TV = "es-rMX-w960dp-h540dp-land-xhdpi"
    }
}
