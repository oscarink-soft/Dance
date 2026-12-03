package com.disisot.app.ui.lessondetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.domain.model.Lesson
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LessonDetailUiState {
    data object Loading : LessonDetailUiState
    data class Content(val lesson: Lesson, val position: Int) : LessonDetailUiState
    data class Error(val detail: String?) : LessonDetailUiState
}

class LessonDetailViewModel(
    private val lessonId: String,
    private val repository: LessonRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<LessonDetailUiState>(LessonDetailUiState.Loading)
    val state: StateFlow<LessonDetailUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = LessonDetailUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val lesson = repository.lesson(lessonId)
                val position = repository.catalog().lessons.indexOfFirst { it.id == lessonId } + 1
                LessonDetailUiState.Content(lesson, position)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LessonDetailUiState.Error(e.message)
            }
        }
    }

    companion object {
        fun factory(lessonId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { LessonDetailViewModel(lessonId, appContainer().lessonRepository) }
        }
    }
}
