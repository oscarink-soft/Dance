package com.disisot.app.ui.lessondetail

import com.disisot.app.data.lesson.LessonCatalog
import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.testing.FakeLessonRepository
import com.disisot.app.testing.MainDispatcherRule
import com.disisot.app.testing.lessonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LessonDetailViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val parser = LessonParser()
    private val first = parser.parseLesson(lessonJson(id = "uno", order = 1), "lessons/uno")
    private val second = parser.parseLesson(lessonJson(id = "dos", order = 2), "lessons/dos")
    private val repository = FakeLessonRepository(
        catalogResult = Result.success(LessonCatalog(listOf(first.summary, second.summary))),
        lessons = mapOf("uno" to first, "dos" to second),
    )

    @Test
    fun `carga la leccion con su posicion en la lista`() {
        val state = LessonDetailViewModel("dos", repository).state.value as LessonDetailUiState.Content
        assertEquals("dos", state.lesson.id)
        assertEquals(2, state.position)
    }

    @Test
    fun `una leccion inexistente termina en error`() {
        val state = LessonDetailViewModel("tres", repository).state.value
        assertTrue(state is LessonDetailUiState.Error)
    }
}
