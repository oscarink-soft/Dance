package com.disisot.app.data.lesson

import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.LessonSummary

/** Una carpeta de lección que no se pudo leer, con el motivo. */
data class LessonProblem(val folder: String, val reason: String)

data class LessonCatalog(
    val lessons: List<LessonSummary>,
    val problems: List<LessonProblem> = emptyList(),
)

interface LessonRepository {
    suspend fun catalog(): LessonCatalog
    suspend fun lesson(id: String): Lesson
}

class LessonNotFoundException(id: String) : Exception("No existe la lección \"$id\"")
