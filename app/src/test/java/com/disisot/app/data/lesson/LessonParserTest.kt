package com.disisot.app.data.lesson

import com.disisot.app.domain.model.LessonLevel
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.testing.lessonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LessonParserTest {

    private val parser = LessonParser()

    @Test
    fun `lee una leccion valida con todos sus cuadros`() {
        val lesson = parser.parseLesson(lessonJson(frameTimes = listOf(0, 33, 66, 100)), "lessons/paso")

        assertEquals("paso-prueba", lesson.id)
        assertEquals("lessons/paso", lesson.folder)
        assertEquals(4, lesson.frames.size)
        assertEquals(PoseLandmark.COUNT, lesson.frames.first().landmarks.size)
        assertEquals(100L, lesson.durationMs)
        assertEquals(720, lesson.video.width)
        assertEquals(1280, lesson.video.height)
        assertEquals("synthetic", lesson.sourceKind)
        assertEquals(LessonLevel.BEGINNER, lesson.summary.level)
        assertEquals(setOf(1, 2, 3, 5, 6, 7), lesson.summary.stepCounts)
    }

    @Test
    fun `desempaqueta x, y, z y visibilidad en ese orden`() {
        val lesson = parser.parseLesson(lessonJson(frameTimes = listOf(0)), "f")
        val nose = lesson.frames.first()[PoseLandmark.NOSE]
        assertEquals(0.0f, nose.x, 1e-6f)
        assertEquals(0.1f, nose.y, 1e-6f)
        assertEquals(0.2f, nose.z, 1e-6f)
        assertEquals(0.3f, nose.visibility, 1e-6f)
    }

    @Test
    fun `el resumen ignora la lista de cuadros`() {
        val summary = parser.parseSummary(lessonJson(valuesPerFrame = 5))
        assertEquals("paso-prueba", summary.id)
        assertEquals(120, summary.bpm)
    }

    @Test
    fun `ignora campos desconocidos para poder ampliar el formato`() {
        val lesson = parser.parseLesson(lessonJson(extra = "\"campoNuevo\": {\"a\": 1},"), "f")
        assertEquals("paso-prueba", lesson.id)
    }

    @Test
    fun `rechaza cuadros que no tienen 33 puntos`() {
        val error = assertThrows(LessonFormatException::class.java) {
            parser.parseLesson(lessonJson(valuesPerFrame = 128), "f")
        }
        assertTrue(error.message!!.contains("128 valores"))
    }

    @Test
    fun `rechaza tiempos que no avanzan`() {
        val error = assertThrows(LessonFormatException::class.java) {
            parser.parseLesson(lessonJson(frameTimes = listOf(0, 40, 40)), "f")
        }
        assertTrue(error.message!!.contains("crecientes"))
    }

    @Test
    fun `rechaza una leccion sin cuadros`() {
        assertThrows(LessonFormatException::class.java) {
            parser.parseLesson(lessonJson(frameTimes = emptyList()), "f")
        }
    }

    @Test
    fun `rechaza versiones de formato futuras`() {
        val error = assertThrows(LessonFormatException::class.java) {
            parser.parseSummary(lessonJson(formatVersion = 2))
        }
        assertTrue(error.message!!.contains("formatVersion 2"))
    }

    @Test
    fun `rechaza bpm fuera de rango`() {
        assertThrows(LessonFormatException::class.java) { parser.parseSummary(lessonJson(bpm = 0)) }
        assertThrows(LessonFormatException::class.java) { parser.parseSummary(lessonJson(bpm = 400)) }
    }

    @Test
    fun `rechaza tiempos de paso fuera de la cuenta`() {
        assertThrows(LessonFormatException::class.java) { parser.parseSummary(lessonJson(stepCounts = listOf(1, 9))) }
    }

    @Test
    fun `rechaza un nivel desconocido`() {
        assertThrows(LessonFormatException::class.java) { parser.parseSummary(lessonJson(level = "experto")) }
    }

    @Test
    fun `rechaza un JSON mal formado o sin campos obligatorios`() {
        assertThrows(LessonFormatException::class.java) { parser.parseSummary("{ esto no es json") }
        assertThrows(LessonFormatException::class.java) { parser.parseSummary("""{"formatVersion": 1, "id": "x"}""") }
    }

    @Test
    fun `el titulo se resuelve por idioma con respaldo en espanol`() {
        val summary = parser.parseSummary(lessonJson())
        assertEquals("Test step", summary.title.resolve(Locale.ENGLISH))
        assertEquals("Paso de prueba", summary.title.resolve(Locale.forLanguageTag("es-MX")))
        assertEquals("Paso de prueba", summary.title.resolve(Locale.FRENCH))
    }
}
