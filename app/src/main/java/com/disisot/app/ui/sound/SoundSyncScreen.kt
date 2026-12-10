package com.disisot.app.ui.sound

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.R
import com.disisot.app.audio.LatencyCalibration
import com.disisot.app.audio.LatencyOffsets
import com.disisot.app.audio.OutputKind
import com.disisot.app.ui.components.AdaptiveBox
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.components.TopRow
import com.disisot.app.ui.components.horizontalMargin
import com.disisot.app.ui.components.isWideLayout
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Sizes
import com.disisot.app.ui.theme.Spacing
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun SoundSyncRoute(
    onBack: () -> Unit,
    viewModel: SoundSyncViewModel = viewModel(factory = SoundSyncViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.onStart()
            try {
                awaitCancellation()
            } finally {
                viewModel.onStop()
            }
        }
    }
    SoundSyncScreen(
        state = state,
        onBack = onBack,
        onBegin = viewModel::begin,
        onTap = viewModel::onTap,
        onAdjust = viewModel::adjust,
    )
}

/**
 * Pantalla de "Sincronizar el sonido", sin estado. [flashTimeMs]: en las pruebas, el instante que
 * se dibuja (null = el reloj de la pantalla, en cada cuadro).
 */
@Composable
fun SoundSyncScreen(
    state: SoundSyncUiState,
    onBack: () -> Unit,
    onBegin: () -> Unit,
    onTap: (Long) -> Unit,
    onAdjust: (Int) -> Unit,
    modifier: Modifier = Modifier,
    flashTimeMs: Long? = null,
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
                start = { BackTextButton(stringResource(R.string.action_back), onBack) },
            )
            if (state.step == SyncStep.LISTENING) {
                TapArea(state, onTap, wide, Modifier.weight(1f).padding(horizontal = margin, vertical = Spacing.lg))
                return@Column
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = margin)
                    .widthIn(max = 640.dp),
            ) {
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = stringResource(R.string.sync_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.lg))
                when (state.step) {
                    SyncStep.INTRO -> Intro(state, onBegin)
                    SyncStep.RESULT -> Result(state, onBegin, onBack, onAdjust, flashTimeMs, wide)
                    SyncStep.UNEVEN -> Message(
                        title = stringResource(R.string.sync_uneven_title),
                        body = stringResource(R.string.sync_uneven_body),
                        action = stringResource(R.string.sync_repeat),
                        onAction = onBegin,
                    )
                    SyncStep.UNAVAILABLE -> Message(
                        title = stringResource(R.string.sync_unavailable_title),
                        body = stringResource(R.string.sync_unavailable_body),
                        action = stringResource(R.string.action_back),
                        onAction = onBack,
                    )
                    SyncStep.LISTENING -> Unit
                }
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

@Composable
private fun OutputLine(state: SoundSyncUiState) {
    val output = state.output ?: return
    Text(
        text = stringResource(R.string.sync_output, outputLabel(output)),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun Intro(state: SoundSyncUiState, onBegin: () -> Unit) {
    Body(stringResource(R.string.sync_intro), strong = true)
    Spacer(Modifier.height(Spacing.md))
    Body(stringResource(R.string.sync_intro_tip))
    Spacer(Modifier.height(Spacing.xl))
    OutputLine(state)
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = stringResource(R.string.sync_current, state.offsetMs),
        style = MaterialTheme.typography.bodyMedium,
        color = DanceTheme.colors.muted,
    )
    Spacer(Modifier.height(Spacing.xxl))
    PrimaryButton(text = stringResource(R.string.sync_start), onClick = onBegin, modifier = Modifier.widthIn(max = 420.dp))
}

@Composable
private fun Body(text: String, strong: Boolean = false) {
    Text(
        text = text,
        style = if (strong) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
        color = if (strong) MaterialTheme.colorScheme.onBackground else DanceTheme.colors.muted,
    )
}

@Composable
private fun Message(title: String, body: String, action: String, onAction: () -> Unit) {
    Text(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(Spacing.sm))
    Body(body)
    Spacer(Modifier.height(Spacing.xxl))
    PrimaryButton(text = action, onClick = onAction, modifier = Modifier.widthIn(max = 420.dp))
}

/**
 * Mientras se mide: toda la zona acepta toques (con su instante exacto) y el OK del control. El
 * círculo se ilumina con cada toque, no con el golpe: así se sigue el sonido y no la pantalla.
 */
@Composable
private fun TapArea(state: SoundSyncUiState, onTap: (Long) -> Unit, wide: Boolean, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    var lastTapMs by remember { mutableLongStateOf(NEVER) }
    var lit by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(lastTapMs) {
        if (lastTapMs == NEVER) return@LaunchedEffect
        lit = true
        delay(FLASH_MS)
        lit = false
    }
    val description = stringResource(R.string.sync_tap_description)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || event.key !in TAP_KEYS) return@onKeyEvent false
                if (event.nativeKeyEvent.repeatCount == 0) {
                    lastTapMs = event.nativeKeyEvent.eventTime
                    onTap(event.nativeKeyEvent.eventTime)
                }
                true
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        for (change in event.changes) {
                            if (change.pressed && !change.previousPressed) {
                                lastTapMs = change.uptimeMillis
                                onTap(change.uptimeMillis)
                            }
                        }
                    }
                }
            }
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.sync_tap),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.xl))
        PulseCircle(lit = lit, modifier = Modifier.weight(1f, fill = false).widthIn(max = if (wide) 260.dp else 300.dp).fillMaxWidth())
        Spacer(Modifier.height(Spacing.xl))
        Text(
            text = stringResource(R.string.sync_progress, state.taps, state.totalTaps),
            style = MaterialTheme.typography.titleLarge,
            color = DanceTheme.colors.brandText,
        )
        Spacer(Modifier.height(Spacing.md))
        ProgressDots(done = state.taps, total = state.totalTaps)
    }
}

/** Círculo: lleno de color de marca mientras destella; si no, solo el contorno. */
@Composable
private fun PulseCircle(lit: Boolean, modifier: Modifier) {
    val fill = MaterialTheme.colorScheme.primary
    val ring = DanceTheme.colors.muted
    Canvas(modifier.aspectRatio(1f)) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        if (lit) {
            drawCircle(fill, radius, center)
        } else {
            val stroke = 3.dp.toPx()
            drawCircle(ring, radius - stroke / 2f, center, style = Stroke(stroke))
        }
    }
}

@Composable
private fun ProgressDots(done: Int, total: Int) {
    val on = MaterialTheme.colorScheme.primary
    val off = DanceTheme.colors.line
    Canvas(Modifier.size(width = (total * 16).dp, height = 10.dp)) {
        val step = size.width / total
        val radius = minOf(step * 0.3f, size.height / 2f)
        for (i in 0 until total) {
            drawCircle(if (i < done) on else off, radius, Offset(step * (i + 0.5f), size.height / 2f))
        }
    }
}

/**
 * Resultado: cuánto va atrasada la salida (ya compensado) y el ajuste fino con la clave sonando y
 * el círculo destellando en cada golpe, ya con la compensación aplicada.
 */
@Composable
private fun Result(
    state: SoundSyncUiState,
    onRepeat: () -> Unit,
    onDone: () -> Unit,
    onAdjust: (Int) -> Unit,
    flashTimeMs: Long?,
    wide: Boolean,
) {
    Text(
        text = resultText(state),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(Spacing.sm))
    OutputLine(state)
    Spacer(Modifier.height(Spacing.xxl))
    Kicker(stringResource(R.string.sync_fine_title))
    Spacer(Modifier.height(Spacing.sm))
    Body(stringResource(R.string.sync_fine_body))
    Spacer(Modifier.height(Spacing.xl))
    var nowMs by remember { mutableLongStateOf(flashTimeMs ?: 0L) }
    if (flashTimeMs == null) {
        LaunchedEffect(Unit) { while (true) withFrameMillis { nowMs = it } }
    }
    val sinceFirst = nowMs - state.firstBeatMs
    val lit = sinceFirst >= 0 && sinceFirst % LatencyCalibration.PERIOD_MS.toLong() < FLASH_MS
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        PulseCircle(lit = lit, modifier = Modifier.size(if (wide) 120.dp else 96.dp))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = stringResource(R.string.sync_value, state.offsetMs),
                style = MaterialTheme.typography.displaySmall,
                color = DanceTheme.colors.brandText,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StepButton(
                    text = stringResource(R.string.sync_less),
                    description = stringResource(R.string.sync_less_description),
                    enabled = state.offsetMs > LatencyOffsets.MIN_MS,
                    onClick = { onAdjust(-LatencyOffsets.STEP_MS) },
                )
                StepButton(
                    text = stringResource(R.string.sync_more),
                    description = stringResource(R.string.sync_more_description),
                    enabled = state.offsetMs < LatencyOffsets.MAX_MS,
                    onClick = { onAdjust(LatencyOffsets.STEP_MS) },
                )
            }
        }
    }
    Spacer(Modifier.height(Spacing.xxl))
    if (wide) {
        // En la tele no caben uno sobre otro sin desplazar.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            PrimaryButton(text = stringResource(R.string.sync_done), onClick = onDone, modifier = Modifier.widthIn(max = 320.dp))
            RepeatButton(onRepeat, Modifier.widthIn(max = 320.dp))
        }
    } else {
        PrimaryButton(text = stringResource(R.string.sync_done), onClick = onDone, modifier = Modifier.widthIn(max = 420.dp))
        Spacer(Modifier.height(Spacing.md))
        RepeatButton(onRepeat, Modifier.widthIn(max = 420.dp))
    }
}

@Composable
private fun RepeatButton(onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.buttonHeight),
    ) {
        Text(stringResource(R.string.sync_repeat), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun StepButton(text: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .heightIn(min = Sizes.touchTarget)
            .semantics { contentDescription = description },
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun resultText(state: SoundSyncUiState): String {
    val offset = state.offsetMs
    val output = state.output
    val name = output?.name?.trim().orEmpty()
    val (late, early, onTime) = when (output?.kind) {
        null, OutputKind.PHONE_SPEAKER ->
            Triple(R.string.sync_late_speaker, R.string.sync_early_speaker, R.string.sync_on_time_speaker)
        OutputKind.WIRED, OutputKind.USB ->
            Triple(R.string.sync_late_headphones, R.string.sync_early_headphones, R.string.sync_on_time_headphones)
        OutputKind.HDMI -> Triple(R.string.sync_late_tv, R.string.sync_early_tv, R.string.sync_on_time_tv)
        // Bluetooth puede ser bocina o audífonos: se nombra el aparato.
        OutputKind.BLUETOOTH, OutputKind.OTHER -> return when {
            name.isEmpty() -> when {
                abs(offset) < LatencyCalibration.ON_TIME_MS -> stringResource(R.string.sync_on_time_generic)
                offset > 0 -> stringResource(R.string.sync_late_generic, offset)
                else -> stringResource(R.string.sync_early_generic, -offset)
            }
            abs(offset) < LatencyCalibration.ON_TIME_MS -> stringResource(R.string.sync_on_time_named, name)
            offset > 0 -> stringResource(R.string.sync_late_named, name, offset)
            else -> stringResource(R.string.sync_early_named, name, -offset)
        }
    }
    return when {
        abs(offset) < LatencyCalibration.ON_TIME_MS -> stringResource(onTime)
        offset > 0 -> stringResource(late, offset)
        else -> stringResource(early, -offset)
    }
}

/** Teclas que cuentan como toque: OK del control, Enter y espacio. */
private val TAP_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA)

private const val FLASH_MS = 120L
private const val NEVER = Long.MIN_VALUE
