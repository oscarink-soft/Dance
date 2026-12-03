package com.disisot.app.data.lesson

import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Valida las lecciones que se distribuyen dentro de la app (assets/lessons). */
class BundledLessonsTest {

    @Test
    fun `todas las lecciones incluidas se leen sin problemas`() = runTest {
        val repo = AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS), ioDispatcher = StandardTestDispatcher(testScheduler))
        val catalog = repo.catalog()

        assertTrue("Problemas: ${catalog.problems}", catalog.problems.isEmpty())
        assertEquals(listOf("salsa-basico-adelante-atras", "salsa-basico-lateral"), catalog.lessons.map { it.id })

        for (summary in catalog.lessons) {
            val lesson = repo.lesson(summary.id)
            assertTrue(lesson.frames.all { it.landmarks.size == PoseLandmark.COUNT })
            assertTrue(lesson.frames.all { frame -> frame.landmarks.all { it.x in 0f..1f && it.y in 0f..1f } })
            // Una vuelta de la secuencia dura lo mismo que los 8 tiempos a ese bpm (±1 cuadro).
            val frameMs = 1000.0 / lesson.fps
            assertTrue(abs(lesson.durationMs + frameMs - summary.cycleDurationMs) <= frameMs)
            assertTrue("Falta ${lesson.video.file}", File(MAIN_ASSETS, "${lesson.folder}/${lesson.video.file}").isFile)
        }
    }
}
