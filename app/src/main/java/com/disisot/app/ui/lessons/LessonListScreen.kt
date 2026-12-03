package com.disisot.app.ui.lessons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.R
import com.disisot.app.domain.model.LessonSummary
import com.disisot.app.ui.components.AdaptiveBox
import com.disisot.app.ui.components.CountBar
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.components.TopRow
import com.disisot.app.ui.components.Wordmark
import com.disisot.app.ui.components.horizontalMargin
import com.disisot.app.ui.components.isWideLayout
import com.disisot.app.ui.lessonMeta
import com.disisot.app.ui.lessonNumber
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Sizes
import com.disisot.app.ui.theme.Spacing

@Composable
fun LessonListRoute(
    onOpenLesson: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LessonListViewModel = viewModel(factory = LessonListViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LessonListScreen(
        state = state,
        onOpenLesson = onOpenLesson,
        onOpenSettings = onOpenSettings,
        onRetry = viewModel::retry,
    )
}

/** Pantalla de inicio. En horizontal o en el televisor, presentación a la izquierda y lista a la derecha. */
@Composable
fun LessonListScreen(
    state: LessonListUiState,
    onOpenLesson: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AdaptiveBox(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val margin = horizontalMargin()
        val firstLesson = (state as? LessonListUiState.Content)?.lessons?.firstOrNull()
        if (isWideLayout()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = margin),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxxl),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .padding(bottom = Spacing.xl),
                ) {
                    TopRow(start = { Wordmark(stringResource(R.string.wordmark)) })
                    Spacer(Modifier.weight(1f))
                    Hero(large = true)
                    Spacer(Modifier.weight(1f))
                    if (firstLesson != null) {
                        PrimaryButton(
                            text = stringResource(R.string.lessons_start_first),
                            onClick = { onOpenLesson(firstLesson.id) },
                            modifier = Modifier.widthIn(max = 420.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                ) {
                    TopRow(start = {}, end = { SettingsLink(onOpenSettings) })
                    LessonListBody(state, onOpenLesson, onRetry, Modifier.weight(1f)) {}
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopRow(
                    modifier = Modifier.padding(start = margin, end = margin - Spacing.sm),
                    start = { Wordmark(stringResource(R.string.wordmark)) },
                    end = { SettingsLink(onOpenSettings) },
                )
                LessonListBody(state, onOpenLesson, onRetry, Modifier.weight(1f), rowPadding = margin) {
                    item(key = "hero") {
                        Hero(
                            large = false,
                            modifier = Modifier.padding(start = margin, end = margin, top = Spacing.xxl, bottom = Spacing.xl),
                        )
                    }
                }
                if (firstLesson != null) {
                    PrimaryButton(
                        text = stringResource(R.string.lessons_start_first),
                        onClick = { onOpenLesson(firstLesson.id) },
                        modifier = Modifier.padding(horizontal = margin, vertical = Spacing.lg),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsLink(onOpenSettings: () -> Unit) {
    TextButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = Sizes.touchTarget)) {
        Text(
            text = stringResource(R.string.action_settings),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun Hero(large: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        Kicker(stringResource(R.string.lessons_kicker))
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = stringResource(R.string.lessons_title),
            style = if (large) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = stringResource(R.string.lessons_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = DanceTheme.colors.muted,
            modifier = Modifier.widthIn(max = 440.dp),
        )
        Spacer(Modifier.height(Spacing.xl))
        CountBar(counts = 8, stepCounts = setOf(1, 2, 3, 5, 6, 7), large = large, cellWidth = if (large) 40.dp else 32.dp)
    }
}

@Composable
private fun LessonListBody(
    state: LessonListUiState,
    onOpenLesson: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    rowPadding: androidx.compose.ui.unit.Dp = 0.dp,
    header: LazyListScope.() -> Unit,
) {
    LazyColumn(modifier = modifier.fillMaxWidth()) {
        header()
        when (state) {
            LessonListUiState.Loading -> item(key = "loading") {
                Row(
                    modifier = Modifier.padding(horizontal = rowPadding, vertical = Spacing.xl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(Spacing.lg))
                    Text(stringResource(R.string.lessons_loading), style = MaterialTheme.typography.bodyLarge)
                }
            }

            is LessonListUiState.Error -> item(key = "error") {
                Column(Modifier.padding(horizontal = rowPadding, vertical = Spacing.xl)) {
                    Text(stringResource(R.string.lessons_error), style = MaterialTheme.typography.titleMedium)
                    state.detail?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = DanceTheme.colors.muted)
                    }
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }

            is LessonListUiState.Content -> {
                if (state.lessons.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.lessons_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = rowPadding, vertical = Spacing.xl),
                        )
                    }
                }
                item(key = "top-divider") { HorizontalDivider(color = DanceTheme.colors.line) }
                itemsIndexed(state.lessons, key = { _, lesson -> lesson.id }) { index, lesson ->
                    LessonRow(
                        number = lessonNumber(index + 1),
                        lesson = lesson,
                        onClick = { onOpenLesson(lesson.id) },
                        horizontalPadding = rowPadding,
                    )
                    HorizontalDivider(color = DanceTheme.colors.line)
                }
                if (state.problems.isNotEmpty()) {
                    item(key = "problems") {
                        Text(
                            text = pluralStringResource(
                                R.plurals.lessons_problems,
                                state.problems.size,
                                state.problems.size,
                                state.problems.joinToString("; ") { "${it.folder} (${it.reason})" },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = DanceTheme.colors.muted,
                            modifier = Modifier.padding(horizontal = rowPadding, vertical = Spacing.lg),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonRow(
    number: String,
    lesson: LessonSummary,
    onClick: () -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp,
) {
    val title = lesson.title.resolve()
    val openDescription = stringResource(R.string.lessons_open, title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = openDescription }
            .padding(horizontal = horizontalPadding, vertical = Spacing.xl),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.headlineLarge,
            color = DanceTheme.colors.brandText,
            modifier = Modifier.width(72.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(Spacing.xs))
            Text(text = lessonMeta(lesson), style = MaterialTheme.typography.bodyMedium, color = DanceTheme.colors.muted)
        }
        Box(Modifier.padding(start = Spacing.md, top = Spacing.xs)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward),
                contentDescription = null,
                tint = DanceTheme.colors.muted,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
