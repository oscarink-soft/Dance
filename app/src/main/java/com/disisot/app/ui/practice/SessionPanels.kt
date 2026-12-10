package com.disisot.app.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disisot.app.R
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.scoring.AngleGroup
import com.disisot.app.domain.scoring.PracticeScore
import com.disisot.app.ui.components.CountBar
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.theme.Bricolage
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing

/** Aviso grande con una franja de color: verde listo, amarillo corrige, rosa no te vemos. */
@Composable
fun StatusBanner(title: String, body: String?, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .widthIn(max = 640.dp)
            .height(IntrinsicSize.Min)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(accent, RoundedCornerShape(3.dp)),
        )
        Spacer(Modifier.width(Spacing.lg))
        Column {
            Text(text = title, style = MaterialTheme.typography.headlineLarge, color = Color.White)
            if (body != null) {
                Spacer(Modifier.height(Spacing.xs))
                Text(text = body, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.82f))
            }
        }
    }
}

/**
 * La cuenta mientras se baila: el número enorme (se lee a 3 m o en el televisor), si toca paso o
 * pausa, la vuelta y la barra de 8 tiempos con el actual marcado.
 *
 * Colores del número: blanco en la entrada, mango en los tiempos con paso, gris en las pausas.
 * [warning]: aviso de encuadre durante los 2 s de gracia antes de la pausa automática.
 */
@Composable
fun CountDisplay(
    session: SessionView,
    countsPerCycle: Int,
    stepCounts: Set<Int>,
    warning: String?,
    large: Boolean,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = DanceTheme.colors
    val count = session.count
    val countIn = session.phase == SessionPhase.COUNT_IN
    val isStep = count != null && count in stepCounts
    val numberColor = when {
        countIn -> Color.White
        isStep -> MaterialTheme.colorScheme.primary
        else -> Color.White.copy(alpha = 0.55f)
    }
    val hint = when {
        warning != null -> warning
        countIn -> stringResource(R.string.session_get_ready)
        count != null && !isStep -> stringResource(R.string.session_rest)
        else -> null
    }
    val lap = if (session.loop) {
        stringResource(R.string.session_lap_loop, session.lap + 1)
    } else {
        stringResource(R.string.session_lap, session.lap + 1, session.laps)
    }
    val numberSize = if (large) 136.sp else 96.sp
    val countDescription = count?.let { stringResource(R.string.count_current_description, it) }.orEmpty()

    val number: @Composable () -> Unit = {
        Text(
            text = count?.toString() ?: "–",
            fontFamily = Bricolage,
            fontWeight = FontWeight.ExtraBold,
            fontSize = numberSize,
            lineHeight = numberSize,
            color = numberColor,
            modifier = Modifier
                .widthIn(min = numberSize.value.dp * 0.62f)
                .semantics { contentDescription = countDescription },
        )
    }
    val labels: @Composable () -> Unit = {
        Column(Modifier.padding(bottom = if (large) 22.dp else 14.dp)) {
            if (hint != null) {
                Text(
                    text = hint,
                    style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
                    color = if (warning != null) colors.feedbackClose else Color.White,
                )
            }
            Text(
                text = lap,
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
    val bar: @Composable (Modifier) -> Unit = { barModifier ->
        CountBar(
            counts = countsPerCycle,
            stepCounts = stepCounts,
            activeCount = count,
            cellWidth = if (large) 56.dp else 44.dp,
            large = true,
            modifier = barModifier,
        )
    }

    if (wide) {
        Row(verticalAlignment = Alignment.Bottom, modifier = modifier) {
            number()
            Spacer(Modifier.width(Spacing.lg))
            labels()
            Spacer(Modifier.weight(1f).widthIn(min = Spacing.xl))
            bar(Modifier.padding(bottom = if (large) 22.dp else 14.dp).widthIn(max = 520.dp))
        }
    } else {
        Column(modifier) {
            Row(verticalAlignment = Alignment.Bottom) {
                number()
                Spacer(Modifier.width(Spacing.lg))
                labels()
            }
            bar(Modifier)
        }
    }
}

/**
 * Fin de la práctica sin bucle: el puntaje (total, postura y brazos), un consejo según lo más
 * flojo, y volver a empezar. Sin instructor ([scored] = false) no hay puntaje que mostrar.
 */
@Composable
fun FinishedPanel(
    session: SessionView,
    large: Boolean,
    onAgain: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scored: Boolean = true,
) {
    val score = session.score.takeIf { scored }
    Column(modifier.widthIn(max = 640.dp)) {
        Kicker(stringResource(R.string.session_finished_kicker))
        Spacer(Modifier.height(Spacing.sm))
        if (score != null) {
            ScoreSummary(score, large)
        } else {
            Text(
                text = stringResource(if (scored) R.string.score_missing_title else R.string.session_finished_steps_title),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        val speed = stringResource(R.string.control_speed_value, formatSpeed(session.speed))
        val summary = pluralStringResource(R.plurals.session_finished_summary, session.laps, session.laps, speed)
        val advice = when {
            !scored -> stringResource(R.string.session_finished_steps_body)
            score == null -> stringResource(R.string.score_missing_body)
            score.overall >= GREAT_SCORE && session.speed < 1f -> stringResource(R.string.score_advice_faster)
            score.overall >= GREAT_SCORE -> stringResource(R.string.score_advice_next)
            score.weakest == AngleGroup.ARMS -> stringResource(R.string.score_advice_arms)
            score.weakest == AngleGroup.POSTURE -> stringResource(R.string.score_advice_posture)
            else -> stringResource(R.string.score_advice_even)
        }
        Text(
            text = "$summary $advice",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.82f),
        )
        Spacer(Modifier.height(Spacing.xl))
        // En un teléfono angosto el segundo botón pasa abajo en lugar de partirse en dos líneas.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            PrimaryButton(
                text = stringResource(R.string.session_again),
                onClick = onAgain,
                modifier = Modifier.width(220.dp),
            )
            TextButton(onClick = onBack, modifier = Modifier.height(60.dp)) {
                Text(
                    text = stringResource(R.string.session_back),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Pausa manual; si ya bailaste un rato, muestra el puntaje hasta ahora (útil en bucle). */
@Composable
fun PausedPanel(session: SessionView, modifier: Modifier = Modifier) {
    Column(modifier) {
        StatusBanner(
            title = stringResource(R.string.session_paused_title),
            body = stringResource(R.string.session_paused_body),
            accent = DanceTheme.colors.muted,
        )
        val score = session.score ?: return@Column
        Spacer(Modifier.height(Spacing.md))
        val none = stringResource(R.string.score_none)
        Text(
            text = stringResource(
                R.string.score_so_far,
                score.overall,
                score.posture?.toString() ?: none,
                score.arms?.toString() ?: none,
            ),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(start = 22.dp),
        )
    }
}

/** Número grande con su calificación y una barra por grupo. */
@Composable
fun ScoreSummary(score: PracticeScore, large: Boolean, modifier: Modifier = Modifier) {
    val none = stringResource(R.string.score_none)
    val description = stringResource(
        R.string.score_description,
        score.overall,
        score.posture?.toString() ?: none,
        score.arms?.toString() ?: none,
    )
    val numberSize = if (large) 112.sp else 84.sp
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = score.overall.toString(),
                fontFamily = Bricolage,
                fontWeight = FontWeight.ExtraBold,
                fontSize = numberSize,
                lineHeight = numberSize,
                color = Color.White,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.padding(bottom = if (large) 18.dp else 12.dp)) {
                Text(
                    text = stringResource(scoreLabel(score.overall)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = scoreColor(score.overall),
                )
                Text(
                    text = stringResource(R.string.score_out_of),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        ScoreBar(stringResource(R.string.score_posture), score.posture)
        Spacer(Modifier.height(Spacing.sm))
        ScoreBar(stringResource(R.string.score_arms), score.arms)
    }
}

@Composable
private fun ScoreBar(label: String, value: Int?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(max = 440.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.width(92.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .height(10.dp)
                .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(5.dp)),
        ) {
            if (value != null && value > 0) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(value / 100f)
                        .background(scoreColor(value), RoundedCornerShape(5.dp)),
                )
            }
        }
        Text(
            text = value?.toString() ?: stringResource(R.string.score_none),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.End,
            modifier = Modifier.width(48.dp),
        )
    }
}

/** Aviso de poca luz, arriba a la izquierda, solo mientras no se baila. */
@Composable
fun LowLightHint(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.5f), shape)
            .height(IntrinsicSize.Min)
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(DanceTheme.colors.feedbackClose, RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(text = stringResource(R.string.low_light_title), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                text = stringResource(R.string.low_light_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

private const val GREAT_SCORE = 90

private fun scoreLabel(score: Int): Int = when {
    score >= GREAT_SCORE -> R.string.score_excellent
    score >= 75 -> R.string.score_very_good
    score >= 55 -> R.string.score_good
    else -> R.string.score_keep_going
}

/** Mismos colores que el esqueleto: verde, amarillo, rosa. */
@Composable
private fun scoreColor(score: Int): Color = when {
    score >= 80 -> DanceTheme.colors.feedbackGood
    score >= 60 -> DanceTheme.colors.feedbackClose
    else -> DanceTheme.colors.feedbackOff
}
