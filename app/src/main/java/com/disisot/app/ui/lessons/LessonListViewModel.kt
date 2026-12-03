package com.disisot.app.ui.lessons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.data.lesson.LessonProblem
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.domain.model.LessonSummary
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LessonListUiState {
    data object Loading : LessonListUiState
    data class Content(
        val lessons: List<LessonSummary>,
        val problems: List<LessonProblem> = emptyList(),
    ) : LessonListUiState

    data class Error(val detail: String?) : LessonListUiState
}

class LessonListViewModel(private val repository: LessonRepository) : ViewModel() {

    private val _state = MutableStateFlow<LessonListUiState>(LessonListUiState.Loading)
    val state: StateFlow<LessonListUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.value = LessonListUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val catalog = repository.catalog()
                LessonListUiState.Content(catalog.lessons, catalog.problems)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LessonListUiState.Error(e.message)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LessonListViewModel(appContainer().lessonRepository) }
        }
    }
}
