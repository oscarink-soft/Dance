package com.disisot.app.data.lesson

import com.disisot.app.testing.FakeAssetSource
import com.disisot.app.testing.lessonJson
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetLessonRepositoryTest {

    @Test
    fun `lista las lecciones ordenadas por el campo order`() = runTest {
        val repo = repository(
            "lessons/b/lesson.json" to lessonJson(id = "b", order = 2),
            "lessons/a/lesson.json" to lessonJson(id = "a", order = 3),
            "lessons/c/lesson.json" to lessonJson(id = "c", order = 1),
        )
        assertEquals(listOf("c", "b", "a"), repo.catalog().lessons.map { it.id })
    }

    @Test
    fun `reporta carpetas con problemas sin ocultar las lecciones validas`() = runTest {
        val repo = repository(
            "lessons/buena/lesson.json" to lessonJson(id = "buena"),
            "lessons/rota/lesson.json" to "{ no es json",
            "lessons/sin-json/video.mp4" to "",
            "lessons/repetida/lesson.json" to lessonJson(id = "buena", order = 9),
        )
        val catalog = repo.catalog()

        assertEquals(listOf("buena"), catalog.lessons.map { it.id })
        assertEquals(setOf("rota", "sin-json", "repetida"), catalog.problems.map { it.folder }.toSet())
        assertTrue(catalog.problems.first { it.folder == "sin-json" }.reason.contains("lesson.json"))
    }

    @Test
    fun `carga la leccion completa por id`() = runTest {
        val repo = repository("lessons/carpeta/lesson.json" to lessonJson(id = "mi-paso", frameTimes = listOf(0, 50)))
        val lesson = repo.lesson("mi-paso")

        assertEquals(2, lesson.frames.size)
        assertEquals("lessons/carpeta", lesson.folder)
    }

    @Test
    fun `un id desconocido lanza LessonNotFoundException`() = runTest {
        val repo = repository("lessons/a/lesson.json" to lessonJson(id = "a"))
        assertThrows(LessonNotFoundException::class.java) {
            kotlinx.coroutines.runBlocking { repo.lesson("no-existe") }
        }
    }

    @Test
    fun `sin carpeta de lecciones devuelve un catalogo vacio`() = runTest {
        val catalog = repository().catalog()
        assertTrue(catalog.lessons.isEmpty())
        assertTrue(catalog.problems.isEmpty())
    }

    private fun kotlinx.coroutines.test.TestScope.repository(vararg files: Pair<String, String>) =
        AssetLessonRepository(
            source = FakeAssetSource(files.toMap()),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
}
