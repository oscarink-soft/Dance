package com.disisot.app.domain

import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.domain.model.countAt
import com.disisot.app.testing.lessonJson
import org.junit.Assert.assertEquals
import org.junit.Test

class LessonTimingTest {

    // 120 bpm = 500 ms por tiempo; cuadros cada 100 ms durante 4 s (8 tiempos).
    private val lesson = LessonParser().parseLesson(
        lessonJson(bpm = 120, frameTimes = (0L until 4000L step 100L).toList()),
        "f",
    )

    @Test
    fun `la cuenta avanza un tiempo cada 500 ms a 120 bpm`() {
        assertEquals(1, lesson.countAt(0))
        assertEquals(1, lesson.countAt(499))
        assertEquals(2, lesson.countAt(500))
        assertEquals(8, lesson.countAt(3999))
    }

    @Test
    fun `la cuenta vuelve a 1 despues del 8`() {
        assertEquals(1, lesson.countAt(4000))
        assertEquals(3, lesson.countAt(4000 + 1000))
    }

    @Test
    fun `antes del primer tiempo la cuenta sigue el ciclo hacia atras`() {
        assertEquals(8, lesson.summary.countAt(-1))
    }

    @Test
    fun `frameAt devuelve el cuadro anterior mas cercano`() {
        assertEquals(0L, lesson.instructor!!.frameAt(0).timeMs)
        assertEquals(200L, lesson.instructor!!.frameAt(250).timeMs)
        assertEquals(3900L, lesson.instructor!!.frameAt(3999).timeMs)
    }

    @Test
    fun `frameAt repite la secuencia en bucle`() {
        assertEquals(0L, lesson.instructor!!.frameAt(4000).timeMs)
        assertEquals(300L, lesson.instructor!!.frameAt(4000 + 350).timeMs)
    }

    @Test
    fun `la duracion de un ciclo depende del bpm`() {
        assertEquals(4000L, lesson.summary.cycleDurationMs)
    }
}
