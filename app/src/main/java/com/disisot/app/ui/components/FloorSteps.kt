package com.disisot.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.domain.floor.Foot
import com.disisot.app.domain.floor.Footwork
import com.disisot.app.domain.floor.StepKind
import com.disisot.app.domain.floor.StepSummary
import com.disisot.app.ui.theme.Bricolage
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing

/** "Izquierdo adelante", "Derecho recibe el peso, sin moverse", "Izquierdo vuelve a su lugar"… */
@Composable
fun stepText(step: StepSummary): String {
    val foot = stringResource(if (step.foot == Foot.LEFT) R.string.floor_foot_left else R.string.floor_foot_right)
    return when (step.kind) {
        StepKind.WEIGHT -> stringResource(R.string.floor_step_weight, foot)
        StepKind.HOME -> stringResource(R.string.floor_step_home, foot)
        StepKind.MOVE -> {
            val forward = when (step.forward) {
                1 -> stringResource(R.string.floor_move_forward)
                -1 -> stringResource(R.string.floor_move_back)
                else -> null
            }
            val side = when (step.side) {
                1 -> stringResource(R.string.floor_move_right)
                -1 -> stringResource(R.string.floor_move_left)
                else -> null
            }
            when {
                forward != null && side != null -> stringResource(R.string.floor_step_move, foot, stringResource(R.string.floor_move_both, forward, side))
                forward != null || side != null -> stringResource(R.string.floor_step_move, foot, forward ?: side!!)
                else -> stringResource(R.string.floor_step_small, foot)
            }
        }
    }
}

/** Todos los pasos en palabras, para lectores de pantalla: "1: Izquierdo adelante. 2: …". */
@Composable
fun floorDescription(footwork: Footwork): String {
    val steps = footwork.summaries.map { "${it.count}: ${stepText(it)}." }.joinToString(" ")
    return stringResource(R.string.floor_map_description, steps)
}

/** Lista "paso a paso" con el número de cada tiempo; [activeCount] se resalta. */
@Composable
fun FloorStepList(footwork: Footwork, activeCount: Int?, modifier: Modifier = Modifier) {
    val colors = DanceTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        for (step in footwork.summaries) {
            val active = step.count == activeCount
            Row {
                Text(
                    text = step.count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = Bricolage,
                    color = if (step.foot == Foot.LEFT) colors.brandText else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.width(28.dp),
                )
                Text(
                    text = stepText(step),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (active) FontWeight.SemiBold else null,
                    color = if (active) MaterialTheme.colorScheme.onBackground else colors.muted,
                )
            }
        }
    }
}
