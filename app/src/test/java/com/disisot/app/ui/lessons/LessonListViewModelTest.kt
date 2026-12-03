package com.disisot.app.ui.lessons

import com.disisot.app.data.lesson.LessonCatalog
import com.disisot.app.data.lesson.LessonParser
import com.disisot.app.data.lesson.LessonProblem
import com.disisot.app.testing.FakeLessonRepository
import com.disisot.app.testing.MainDispatcherRule
import com.disisot.app.testing.lessonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class LessonListViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val parser = LessonParser()
    private val lessons = listOf(
        parser.parseSummary(lessonJson(id = "uno", order = 1)),
        parser.parseSummary(lessonJson(id = "dos", order = 2)),
    )

    @Test
    fun `muestra las lecciones del catalogo`() {
        val problem = LessonProblem("rota", "JSON no válido")
        val viewModel = LessonListViewModel(FakeLessonRepository(Result.success(LessonCatalog(lessons, listOf(problem)))))

        val state = viewModel.state.value as LessonListUiState.Content
        assertEquals(listOf("uno", "dos"), state.lessons.map { it.id })
        assertEquals(listOf(problem), state.problems)
    }

    @Test
    fun `muestra el error si el catalogo falla y se recupera al reintentar`() {
        val repository = FakeLessonRepository(Result.failure(IOException("disco ilegible")))
        val viewModel = LessonListViewModel(repository)

        val error = viewModel.state.value
        assertTrue(error is LessonListUiState.Error)
        assertEquals("disco ilegible", (error as LessonListUiState.Error).detail)

        repository.catalogResult = Result.success(LessonCatalog(lessons))
        viewModel.retry()

        assertTrue(viewModel.state.value is LessonListUiState.Content)
        assertEquals(2, repository.catalogCalls)
    }
}
