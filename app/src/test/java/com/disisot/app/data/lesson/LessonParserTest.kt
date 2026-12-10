package com.disisot.app.data.lesson

import com.disisot.app.domain.floor.FloorPoint
import com.disisot.app.domain.floor.FloorStep
import com.disisot.app.domain.floor.Foot
import com.disisot.app.domain.model.LessonLevel
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.rhythm.Clave
import com.disisot.app.domain.rhythm.LessonRhythm
import com.disisot.app.domain.song.SongTiming
import com.disisot.app.domain.song.TempoChange
import com.disisot.app.testing.EXAMPLE_SONG_JSON
import com.disisot.app.testing.lessonJson
import com.disisot.app.testing.stepsOnlyJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(4, lesson.instructor!!.frames.size)
        assertEquals(PoseLandmark.COUNT, lesson.instructor!!.frames.first().landmarks.size)
        assertEquals(100L, lesson.instructor!!.durationMs)
        assertEquals(720, lesson.instructor!!.video.width)
        assertEquals(1280, lesson.instructor!!.video.height)
        assertEquals("synthetic", lesson.instructor!!.sourceKind)
        assertEquals(LessonLevel.BEGINNER, lesson.summary.level)
        assertEquals(setOf(1, 2, 3, 5, 6, 7), lesson.summary.stepCounts)
    }

    @Test
    fun `desempaqueta x, y, z y visibilidad en ese orden`() {
        val lesson = parser.parseLesson(lessonJson(frameTimes = listOf(0)), "f")
        val nose = lesson.instructor!!.frames.first()[PoseLandmark.NOSE]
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
            parser.parseSummary(lessonJson(formatVersion = 3))
        }
        assertTrue(error.message!!.contains("formatVersion 3"))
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

    private fun floor(steps: String, start: String = "\"left\": [-8, 0], \"right\": [8, 0]") =
        "\"floor\": {\"start\": {$start}, \"steps\": [$steps]},"

    private val basicSteps = """
        {"count": 3, "foot": "left", "to": [-8, 0]},
        {"count": 1, "foot": "left", "to": [-8, 16]},
        {"count": 2, "foot": "right"},
        {"count": 5, "foot": "right", "to": [8, -16]},
        {"count": 6, "foot": "left"},
        {"count": 7, "foot": "right", "to": [8, 0]}
    """

    @Test
    fun `lee los pasos vistos desde arriba en orden de la cuenta`() {
        val plan = parser.parseLesson(lessonJson(extra = floor(basicSteps)), "f").floor!!

        assertEquals(FloorPoint(-8f, 0f), plan.start.left)
        assertEquals(FloorPoint(8f, 0f), plan.start.right)
        assertEquals(listOf(1, 2, 3, 5, 6, 7), plan.steps.map { it.count })
        assertEquals(FloorStep(1, Foot.LEFT, FloorPoint(-8f, 16f)), plan.steps[0])
        // Sin "to": cambio de peso en el lugar.
        assertEquals(FloorStep(2, Foot.RIGHT, null), plan.steps[1])
        assertEquals(8, plan.countsPerCycle)
    }

    @Test
    fun `los pasos vistos desde arriba son opcionales`() {
        assertNull(parser.parseLesson(lessonJson(), "f").floor)
    }

    @Test
    fun `rechaza pasos con datos invalidos`() {
        fun message(steps: String, start: String = "\"left\": [-8, 0], \"right\": [8, 0]"): String =
            assertThrows(LessonFormatException::class.java) {
                parser.parseLesson(lessonJson(extra = floor(steps, start)), "f")
            }.message!!

        assertTrue(message("""{"count": 1, "foot": "izquierdo"}""").contains("left o right"))
        assertTrue(message("""{"count": 9, "foot": "left"}""").contains("fuera de rango (1–8)"))
        assertTrue(message("""{"count": 2, "foot": "left"}, {"count": 2, "foot": "right"}""").contains("tiempo 2 tiene dos pasos"))
        assertTrue(message("""{"count": 1, "foot": "left", "to": [1, 2, 3]}""").contains("2 números"))
        assertTrue(message("""{"count": 1, "foot": "left"}""", start = "\"left\": [-800, 0], \"right\": [8, 0]").contains("fuera de rango"))
        assertTrue(message("").contains("al menos un paso"))
    }

    @Test
    fun `rechaza pasos que no vuelven a su lugar al terminar la cuenta`() {
        val error = assertThrows(LessonFormatException::class.java) {
            parser.parseLesson(lessonJson(extra = floor("""{"count": 1, "foot": "left", "to": [-8, 16]}""")), "f")
        }
        assertTrue(error.message!!.contains("pie left queda en [-8, 16] y empezó en [-8, 0]"))
    }

    @Test
    fun `lee el ritmo y si falta usa el del estilo`() {
        val salsa = parser.parseLesson(lessonJson(extra = "\"rhythm\": {\"pattern\": \"salsa\", \"clave\": \"3-2\"},"), "f")
        assertEquals(LessonRhythm("salsa", Clave.SON_3_2), salsa.rhythm)
        val bare = parser.parseLesson(lessonJson(), "f")
        assertEquals(LessonRhythm.defaultFor(bare.summary.style), bare.rhythm)
        val noClave = parser.parseLesson(lessonJson(extra = "\"rhythm\": {\"pattern\": \"salsa\"},"), "f")
        assertEquals(Clave.SON_2_3, noClave.rhythm.clave)
    }

    @Test
    fun `rechaza un ritmo desconocido o una clave mal escrita`() {
        fun message(rhythm: String) = assertThrows(LessonFormatException::class.java) {
            parser.parseLesson(lessonJson(extra = "\"rhythm\": $rhythm,"), "f")
        }.message!!
        assertTrue(message("""{"pattern": "tango"}""").contains("rhythm.pattern"))
        assertTrue(message("""{"pattern": "salsa", "clave": "2:3"}""").contains("rhythm.clave"))
    }

    @Test
    fun `lee una coreografia de solo pasos con su cancion`() {
        val lesson = parser.parseLesson(stepsOnlyJson(), "comunidad/c-basico")

        assertNull(lesson.instructor)
        assertEquals(listOf(1, 2, 3, 5, 6, 7), lesson.floor!!.steps.map { it.count })
        // Sin video, una vuelta es un ciclo de la cuenta: 8 tiempos a 180 bpm.
        assertEquals(lesson.summary.cycleDurationMs, lesson.loopDurationMs)
        val song = lesson.song!!
        assertEquals("Ab3_x-9KLm0", song.youtubeId)
        assertEquals(12_000L, song.startMs)
        assertEquals(95_000L, song.endMs)
        assertEquals(SongTiming(180.0, 12_340, listOf(TempoChange(60_000, 182.0))), song.timing)
    }

    @Test
    fun `la cancion es opcional y una leccion con instructor tambien puede traerla`() {
        assertNull(parser.parseLesson(stepsOnlyJson(song = null), "c").song)
        val withVideo = parser.parseLesson(lessonJson(formatVersion = 2, bpm = 180, extra = "${EXAMPLE_SONG_JSON.trim()},"), "f")
        assertNotNull(withVideo.instructor)
        assertEquals("Ab3_x-9KLm0", withVideo.song!!.youtubeId)
    }

    @Test
    fun `sin instructor hacen falta los pasos`() {
        val error = assertThrows(LessonFormatException::class.java) { parser.parseLesson(stepsOnlyJson(floor = null), "c") }
        assertTrue(error.message!!.startsWith("floor"))
    }

    @Test
    fun `la version 1 sigue pidiendo el video y no admite cancion`() {
        val noVideo = stepsOnlyJson(song = null).replace("\"formatVersion\": 2", "\"formatVersion\": 1")
        assertTrue(assertThrows(LessonFormatException::class.java) { parser.parseLesson(noVideo, "c") }.message!!.startsWith("video"))
        val oldSong = lessonJson(formatVersion = 1, bpm = 180, extra = "${EXAMPLE_SONG_JSON.trim()},")
        assertTrue(assertThrows(LessonFormatException::class.java) { parser.parseLesson(oldSong, "f") }.message!!.contains("formatVersion 2"))
    }

    @Test
    fun `admite hasta 64 cambios de tempo`() {
        fun song(changes: Int): String {
            val segments = (1..changes).joinToString(",") { """{"fromMs": ${12_340 + it * 1_000}, "bpm": 180}""" }
            return """"song": {"youtube": "Ab3_x-9KLm0", "endMs": 95000, "timing": {"bpm": 180, "firstOneMs": 12340, "segments": [$segments]}}"""
        }
        assertEquals(64, parser.parseLesson(stepsOnlyJson(song = song(64)), "c").song!!.timing.segments.size)
        val error = assertThrows(LessonFormatException::class.java) { parser.parseLesson(stepsOnlyJson(song = song(65)), "c") }
        assertTrue(error.message!!.contains("hasta 64"))
    }

    @Test
    fun `el resumen de una coreografia de solo pasos no lee la cancion`() {
        val summary = parser.parseSummary(stepsOnlyJson())
        assertEquals("c-basico", summary.id)
        assertEquals(180, summary.bpm)
    }
}
