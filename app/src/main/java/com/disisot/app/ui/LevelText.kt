package com.disisot.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.disisot.app.R
import com.disisot.app.domain.model.LessonLevel
import com.disisot.app.domain.model.LessonSummary
import java.util.Locale

@Composable
fun levelLabel(level: LessonLevel): String = stringResource(
    when (level) {
        LessonLevel.BEGINNER -> R.string.level_beginner
        LessonLevel.INTERMEDIATE -> R.string.level_intermediate
        LessonLevel.ADVANCED -> R.string.level_advanced
    },
)

/** "8 tiempos · 100 bpm · Principiante" */
@Composable
fun lessonMeta(summary: LessonSummary): String = listOf(
    pluralStringResource(R.plurals.lesson_counts, summary.countsPerCycle, summary.countsPerCycle),
    stringResource(R.string.lesson_bpm, summary.bpm),
    levelLabel(summary.level),
).joinToString(" · ")

/** Número de lección con dos dígitos: 01, 02… */
fun lessonNumber(position: Int): String = String.format(Locale.ROOT, "%02d", position)
