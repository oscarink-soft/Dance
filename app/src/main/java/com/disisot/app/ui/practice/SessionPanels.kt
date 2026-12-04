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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disisot.app.R
import com.disisot.app.domain.practice.SessionPhase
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

/** Fin de la práctica sin bucle. En la Fase 4 aquí irá la puntuación. */
@Composable
fun FinishedPanel(
    session: SessionView,
    onAgain: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.widthIn(max = 640.dp)) {
        Kicker(stringResource(R.string.session_finished_kicker))
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = pluralStringResource(R.plurals.session_finished_title, session.laps, session.laps),
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = stringResource(R.string.session_finished_body, stringResource(R.string.control_speed_value, formatSpeed(session.speed))),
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
