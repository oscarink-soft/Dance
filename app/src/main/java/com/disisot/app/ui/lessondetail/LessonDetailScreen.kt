package com.disisot.app.ui.lessondetail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.R
import com.disisot.app.domain.floor.FloorGrid
import com.disisot.app.domain.floor.FloorPerspective
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.floor.beatsSinceFirstCount
import com.disisot.app.domain.model.Lesson
import com.disisot.app.ui.components.AdaptiveBox
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.CountBar
import com.disisot.app.ui.components.FloorMap
import com.disisot.app.ui.components.FloorMapDefaults
import com.disisot.app.ui.components.FloorStepList
import com.disisot.app.ui.components.drawFloorGridFront
import com.disisot.app.ui.components.floorDescription
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PoseFigure
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.components.TopRow
import com.disisot.app.ui.components.horizontalMargin
import com.disisot.app.ui.components.isWideLayout
import com.disisot.app.ui.lessonNumber
import com.disisot.app.ui.levelLabel
import com.disisot.app.ui.theme.Bricolage
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing
import kotlin.math.roundToInt

@Composable
fun LessonDetailRoute(
    lessonId: String,
    onBack: () -> Unit,
    onPractice: (String) -> Unit,
    viewModel: LessonDetailViewModel = viewModel(key = lessonId, factory = LessonDetailViewModel.factory(lessonId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LessonDetailScreen(state = state, onBack = onBack, onPractice = onPractice, onRetry = viewModel::retry)
}

/**
 * Detalle de una lección: descripción, cuenta, consejos de encuadre y una vista previa de la
 * pose del instructor dibujada desde el JSON. [animatePreview] en false fija la vista previa
 * en [previewTimeMs] (útil para capturas de pantalla).
 */
@Composable
fun LessonDetailScreen(
    state: LessonDetailUiState,
    onBack: () -> Unit,
    onPractice: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    animatePreview: Boolean = true,
    previewTimeMs: Long = 0L,
) {
    AdaptiveBox(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val margin = horizontalMargin()
        val wide = isWideLayout()
        Column(Modifier.fillMaxSize()) {
            TopRow(
                modifier = Modifier.padding(start = margin - Spacing.sm, end = margin),
                start = { BackTextButton(stringResource(R.string.detail_back), onBack) },
            )
            when (state) {
                LessonDetailUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

                is LessonDetailUiState.Error -> Column(Modifier.padding(horizontal = margin, vertical = Spacing.xl)) {
                    Text(stringResource(R.string.detail_error), style = MaterialTheme.typography.titleMedium)
                    state.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DanceTheme.colors.muted) }
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }

                is LessonDetailUiState.Content -> {
                    val lesson = state.lesson
                    val timeMs = previewClock(lesson, animatePreview, previewTimeMs)
                    val footwork = remember(lesson) { lesson.floor?.let(::Footwork) }
                    val floor = remember(lesson, footwork) { footwork?.let { FloorPerspective.of(lesson, it) } }
                    if (wide) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = margin, end = margin, bottom = Spacing.xl),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xxxl),
                        ) {
                            // De frente y desde arriba, lado a lado.
                            Row(
                                modifier = Modifier
                                    .weight(if (footwork != null) 1.1f else 0.8f)
                                    .fillMaxHeight(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                            ) {
                                InstructorPreview(
                                    lesson = lesson,
                                    timeMs = timeMs,
                                    floor = floor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                                if (footwork != null) {
                                    FloorCard(
                                        lesson = lesson,
                                        footwork = footwork,
                                        timeMs = timeMs,
                                        fillHeight = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                            Column(
                                Modifier
                                    .weight(if (footwork != null) 1f else 1.2f)
                                    .fillMaxHeight(),
                            ) {
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    DetailText(lesson, state.position, timeMs, footwork)
                                }
                                PrimaryButton(
                                    text = stringResource(R.string.action_practice),
                                    onClick = { onPractice(lesson.id) },
                                    modifier = Modifier
                                        .padding(top = Spacing.lg)
                                        .widthIn(max = 420.dp),
                                )
                            }
                        }
                    } else {
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = margin),
                        ) {
                            Spacer(Modifier.height(Spacing.lg))
                            DetailHeader(lesson, state.position)
                            Spacer(Modifier.height(Spacing.xl))
                            InstructorPreview(
                                lesson = lesson,
                                timeMs = timeMs,
                                floor = floor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(380.dp),
                            )
                            if (footwork != null) {
                                Spacer(Modifier.height(Spacing.xl))
                                FloorCard(lesson, footwork, timeMs, fillHeight = false, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(Spacing.lg))
                                FloorStepList(footwork, activeCount = lesson.countAt(timeMs))
                            }
                            Spacer(Modifier.height(Spacing.xl))
                            DetailBody(lesson, timeMs)
                            Spacer(Modifier.height(Spacing.xl))
                        }
                        PrimaryButton(
                            text = stringResource(R.string.action_practice),
                            onClick = { onPractice(lesson.id) },
                            modifier = Modifier.padding(horizontal = margin, vertical = Spacing.lg),
                        )
                    }
                }
            }
        }
    }
}

/** Reloj de la vista previa: avanza con los cuadros de pantalla y da la vuelta al terminar el ciclo. */
@Composable
private fun previewClock(lesson: Lesson, animate: Boolean, fixedTimeMs: Long): Long {
    var timeMs by remember(lesson.id) { mutableLongStateOf(fixedTimeMs) }
    if (animate) {
        LaunchedEffect(lesson.id) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { now -> timeMs = now - start }
            }
        }
    }
    return if (animate) timeMs else fixedTimeMs
}

@Composable
private fun DetailText(lesson: Lesson, position: Int, timeMs: Long, footwork: Footwork?) {
    DetailHeader(lesson, position)
    if (footwork != null) {
        Spacer(Modifier.height(Spacing.xl))
        FloorStepList(footwork, activeCount = lesson.countAt(timeMs))
    }
    Spacer(Modifier.height(Spacing.xl))
    DetailBody(lesson, timeMs)
}

/**
 * Los pasos vistos desde arriba, al mismo tiempo que la figura del instructor. La vista de frente
 * casi no deja ver si el pie va adelante o atrás; esta sí. [fillHeight]: el mapa ocupa el alto
 * disponible (pantallas anchas); si no, mide 280 dp.
 */
@Composable
private fun FloorCard(lesson: Lesson, footwork: Footwork, timeMs: Long, fillHeight: Boolean, modifier: Modifier = Modifier) {
    val beat = beatsSinceFirstCount(timeMs - lesson.firstCountMs, lesson.summary.bpm)
    val description = floorDescription(footwork)
    val cellCm = remember(footwork) { FloorGrid.of(footwork).cellCm.roundToInt() }
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        FloorMap(
            footwork = footwork,
            beat = { beat },
            colors = FloorMapDefaults.onSurface(),
            large = true,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.weight(1f) else Modifier.height(280.dp))
                .semantics { contentDescription = description },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.lg),
        ) {
            Text(
                text = stringResource(R.string.floor_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.floor_caption, cellCm),
                style = MaterialTheme.typography.bodySmall,
                color = DanceTheme.colors.muted,
            )
        }
    }
}

@Composable
private fun DetailHeader(lesson: Lesson, position: Int) {
    val summary = lesson.summary
    Kicker(stringResource(R.string.detail_kicker, lessonNumber(position.coerceAtLeast(1)), levelLabel(summary.level)))
    Spacer(Modifier.height(Spacing.md))
    Text(
        text = summary.title.resolve(),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(Spacing.md))
    Text(
        text = summary.description.resolve(),
        style = MaterialTheme.typography.bodyLarge,
        color = DanceTheme.colors.muted,
        modifier = Modifier.widthIn(max = 560.dp),
    )
}

@Composable
private fun DetailBody(lesson: Lesson, timeMs: Long) {
    val summary = lesson.summary
    Stats(lesson)
    Spacer(Modifier.height(Spacing.xxl))
    SectionTitle(stringResource(R.string.detail_count_title))
    Spacer(Modifier.height(Spacing.sm))
    Text(
        text = stringResource(R.string.detail_count_body),
        style = MaterialTheme.typography.bodyMedium,
        color = DanceTheme.colors.muted,
    )
    Spacer(Modifier.height(Spacing.lg))
    CountBar(
        counts = summary.countsPerCycle,
        stepCounts = summary.stepCounts,
        activeCount = lesson.countAt(timeMs),
        large = true,
        cellWidth = 34.dp,
    )
    Spacer(Modifier.height(Spacing.xxl))
    SectionTitle(stringResource(R.string.detail_before_title))
    Spacer(Modifier.height(Spacing.sm))
    Tips()
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun Stats(lesson: Lesson) {
    val summary = lesson.summary
    Column {
        HorizontalDivider(color = DanceTheme.colors.line)
        Row(Modifier.padding(vertical = Spacing.lg)) {
            Stat(summary.countsPerCycle.toString(), stringResource(R.string.detail_stat_counts), Modifier.weight(1f))
            Stat(summary.bpm.toString(), stringResource(R.string.detail_stat_tempo), Modifier.weight(1f))
            Stat(
                stringResource(R.string.detail_duration_value, summary.cycleDurationMs / 1000.0),
                stringResource(R.string.detail_stat_duration),
                Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = DanceTheme.colors.line)
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(text = value, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = DanceTheme.colors.muted)
    }
}

@Composable
private fun Tips() {
    val tips = listOf(
        R.string.tip_distance,
        R.string.tip_full_body,
        R.string.tip_phone_height,
        R.string.tip_cast,
        R.string.tip_colors,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        tips.forEachIndexed { index, tip ->
            Row {
                Text(
                    text = (index + 1).toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = Bricolage,
                    color = DanceTheme.colors.brandText,
                    modifier = Modifier.width(28.dp),
                )
                Text(text = stringResource(tip), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

/**
 * Figura del instructor animada según el tiempo, con el número de la cuenta en la esquina. Si la
 * lección trae los pasos vistos desde arriba, se para sobre la cuadrícula del piso en perspectiva.
 */
@Composable
private fun InstructorPreview(lesson: Lesson, timeMs: Long, floor: FloorPerspective?, modifier: Modifier = Modifier) {
    val count = lesson.countAt(timeMs)
    val isStep = count in lesson.summary.stepCounts
    val countDescription = stringResource(R.string.count_current_description, count)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val gridColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(top = Spacing.xl)
                    .fillMaxHeight()
                    .aspectRatio(lesson.video.aspectRatio),
            ) {
                if (floor != null) {
                    Canvas(Modifier.fillMaxSize()) {
                        val sx = size.width / lesson.video.width
                        val sy = size.height / lesson.video.height
                        drawFloorGridFront(floor, gridColor, 1.dp.toPx()) { x, y -> Offset(x * sx, y * sy) }
                    }
                }
                PoseFigure(
                    frame = lesson.frameAt(timeMs),
                    color = MaterialTheme.colorScheme.onBackground,
                    strokeWidth = 9.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayLarge,
                color = if (isStep) DanceTheme.colors.brandText else DanceTheme.colors.muted,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.lg)
                    .semantics { contentDescription = countDescription },
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.lg),
        ) {
            Text(
                text = stringResource(R.string.detail_preview_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (lesson.sourceKind == "synthetic") {
                Text(
                    text = stringResource(R.string.detail_preview_synthetic),
                    style = MaterialTheme.typography.bodySmall,
                    color = DanceTheme.colors.muted,
                )
            }
        }
    }
}
