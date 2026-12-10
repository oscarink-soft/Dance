package com.disisot.app.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.domain.practice.SessionPhase
import java.text.DecimalFormat

/** Velocidades de práctica, de la más lenta a la normal. */
val PracticeSpeeds = listOf(0.5f, 0.75f, 1f)

/** "0.5", "0.75", "1" con el separador decimal del idioma. */
fun formatSpeed(speed: Float): String = DecimalFormat("0.##").format(speed)

/**
 * Controles de la práctica: pausa, velocidad, bucle, video, vista desde arriba (pasos) y sonido. Solo texto, sin íconos: se leen a
 * distancia y no necesitan aprendizaje. Cada uno mide al menos 48 dp (56 dp en pantallas grandes).
 */
@Composable
fun PracticeControls(
    session: SessionView,
    videoAvailable: Boolean,
    videoVisible: Boolean,
    onTogglePause: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onToggleVideo: () -> Unit,
    large: Boolean,
    floorAvailable: Boolean,
    floorVisible: Boolean,
    onToggleFloor: () -> Unit,
    soundPanelVisible: Boolean,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = if (large) 12.dp else 8.dp
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        val paused = session.phase == SessionPhase.PAUSED
        ControlChip(
            text = stringResource(if (paused) R.string.control_resume else R.string.control_pause),
            selected = paused,
            large = large,
            modifier = Modifier
                .widthIn(min = if (large) 132.dp else 104.dp)
                .clickable(role = Role.Button, onClick = onTogglePause),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (large) 6.dp else 4.dp),
            modifier = Modifier.selectableGroup(),
        ) {
            for (speed in PracticeSpeeds) {
                val label = formatSpeed(speed)
                val description = stringResource(R.string.control_speed_description, label)
                ControlChip(
                    text = stringResource(R.string.control_speed_value, label),
                    selected = speed == session.speed,
                    large = large,
                    modifier = Modifier
                        .semantics { contentDescription = description }
                        .selectable(selected = speed == session.speed, role = Role.RadioButton, onClick = { onSelectSpeed(speed) }),
                )
            }
        }
        ControlChip(
            text = stringResource(R.string.control_loop),
            selected = session.loop,
            large = large,
            modifier = Modifier.toggleable(value = session.loop, role = Role.Switch, onValueChange = { onToggleLoop() }),
        )
        if (videoAvailable) {
            val description = stringResource(R.string.control_video_description)
            ControlChip(
                text = stringResource(R.string.control_video),
                selected = videoVisible,
                large = large,
                modifier = Modifier
                    .semantics { contentDescription = description }
                    .toggleable(value = videoVisible, role = Role.Switch, onValueChange = { onToggleVideo() }),
            )
        }
        if (floorAvailable) {
            val description = stringResource(R.string.control_floor_description)
            ControlChip(
                text = stringResource(R.string.control_floor),
                selected = floorVisible,
                large = large,
                modifier = Modifier
                    .semantics { contentDescription = description }
                    .toggleable(value = floorVisible, role = Role.Switch, onValueChange = { onToggleFloor() }),
            )
        }
        val soundDescription = stringResource(R.string.control_sound_description)
        ControlChip(
            text = stringResource(R.string.control_sound),
            selected = soundPanelVisible,
            large = large,
            modifier = Modifier
                .semantics { contentDescription = soundDescription }
                .toggleable(value = soundPanelVisible, role = Role.Switch, onValueChange = { onToggleSound() }),
        )
    }
}

/**
 * Píldora de texto. Elegida: relleno de marca. Sin elegir: contorno claro sobre un velo oscuro,
 * para leerse sobre cualquier fondo de cámara. [modifier] trae la acción (click/toggle/select).
 */
@Composable
internal fun ControlChip(
    text: String,
    selected: Boolean,
    large: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    val base = Modifier
        .heightIn(min = if (large) 56.dp else 48.dp)
        .clip(shape)
        .then(
            if (selected) {
                Modifier.background(MaterialTheme.colorScheme.primary, shape)
            } else {
                Modifier
                    .background(Color.Black.copy(alpha = 0.35f), shape)
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), shape)
            },
        )
    Box(
        contentAlignment = Alignment.Center,
        modifier = base
            .then(modifier)
            .padding(horizontal = if (large) 22.dp else 16.dp),
    ) {
        Text(
            text = text,
            style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
            textAlign = TextAlign.Center,
        )
    }
}
