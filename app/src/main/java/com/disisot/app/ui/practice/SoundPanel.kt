package com.disisot.app.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.audio.MixSettings
import com.disisot.app.ui.sound.VolumeSlider
import com.disisot.app.ui.sound.volumeText
import com.disisot.app.ui.theme.Spacing

/** Lo que hace el panel Sonido. Cada cambio de volumen suena al instante; se guarda al soltar. */
class SoundPanelActions(
    val onMusic: (Boolean) -> Unit = {},
    val onVoice: (Boolean) -> Unit = {},
    val onMusicVolume: (Float) -> Unit = {},
    val onVoiceVolume: (Float) -> Unit = {},
    val onChangeFinished: () -> Unit = {},
    val onOpenSync: () -> Unit = {},
)

/**
 * Panel Sonido sobre la cámara: música y voz, cada una con su interruptor y su volumen, y el
 * acceso a "Sincronizar el sonido". Mismo velo oscuro que la vista desde arriba.
 *
 * Con el control remoto: arriba y abajo recorren las filas; en un volumen, izquierda y derecha lo
 * cambian.
 */
@Composable
fun SoundPanel(
    sound: MixSettings,
    large: Boolean,
    actions: SoundPanelActions,
    modifier: Modifier = Modifier,
    sideBySide: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    val maxWidth = when {
        sideBySide -> 900.dp
        large -> 620.dp
        else -> 520.dp
    }
    Column(
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.62f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.3f), shape)
            .padding(horizontal = if (large) Spacing.xl else Spacing.lg, vertical = if (large) Spacing.lg else Spacing.md),
        verticalArrangement = Arrangement.spacedBy(if (large) Spacing.md else Spacing.sm),
    ) {
        val music: @Composable (Modifier) -> Unit = { rowModifier ->
            SoundRow(
                label = stringResource(R.string.sound_music),
                enabled = sound.music,
                volume = sound.musicVolume,
                large = large,
                onToggle = actions.onMusic,
                onVolume = actions.onMusicVolume,
                onFinished = actions.onChangeFinished,
                modifier = rowModifier,
            )
        }
        val voice: @Composable (Modifier) -> Unit = { rowModifier ->
            SoundRow(
                label = stringResource(R.string.sound_voice),
                enabled = sound.voice,
                volume = sound.voiceVolume,
                large = large,
                onToggle = actions.onVoice,
                onVolume = actions.onVoiceVolume,
                onFinished = actions.onChangeFinished,
                modifier = rowModifier,
            )
        }
        if (sideBySide) {
            // En horizontal (tele, teléfono acostado) no cabe una fila sobre otra: van lado a lado.
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
                music(Modifier.weight(1f))
                voice(Modifier.weight(1f))
            }
        } else {
            music(Modifier)
            voice(Modifier)
        }
        TextButton(onClick = actions.onOpenSync, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                text = stringResource(R.string.sound_sync),
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                color = Color.White,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}

@Composable
private fun SoundRow(
    label: String,
    enabled: Boolean,
    volume: Float,
    large: Boolean,
    onToggle: (Boolean) -> Unit,
    onVolume: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        ControlChip(
            text = label,
            selected = enabled,
            large = large,
            modifier = Modifier
                .widthIn(min = if (large) 120.dp else 96.dp)
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle),
        )
        VolumeSlider(
            value = volume,
            onValueChange = onVolume,
            onValueChangeFinished = onFinished,
            label = label,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
                inactiveTickColor = Color.White.copy(alpha = 0.5f),
                disabledThumbColor = Color.White.copy(alpha = 0.45f),
                disabledActiveTrackColor = Color.White.copy(alpha = 0.35f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.15f),
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = volumeText(volume),
            style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = if (large) 64.dp else 52.dp),
        )
    }
}
