package com.disisot.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.disisot.app.audio.AudioOutput
import com.disisot.app.data.settings.SoundSettings
import com.disisot.app.ui.sound.VolumeSlider
import com.disisot.app.ui.sound.outputLabel
import com.disisot.app.ui.sound.volumeText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.BuildConfig
import com.disisot.app.R
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.ui.components.AdaptiveBox
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.TopRow
import com.disisot.app.ui.components.horizontalMargin
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenSoundSync: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val sound by viewModel.sound.collectAsStateWithLifecycle()
    // Con un volumen a medio mover y la app en segundo plano, se guarda igual.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onLeave() }
    val soundActions = remember(viewModel, onOpenSoundSync) {
        SoundSettingsActions(
            onMusic = viewModel::setMusic,
            onVoice = viewModel::setVoice,
            onMusicVolume = viewModel::setMusicVolume,
            onVoiceVolume = viewModel::setVoiceVolume,
            onVolumeFinished = viewModel::onVolumeFinished,
            onOpenSync = onOpenSoundSync,
        )
    }
    SettingsScreen(
        themeMode = themeMode,
        onThemeChange = viewModel::setThemeMode,
        onBack = onBack,
        sound = sound,
        soundActions = soundActions,
    )
}

/** Lo que hace la sección Sonido. Los volúmenes se guardan al soltar. */
class SoundSettingsActions(
    val onMusic: (Boolean) -> Unit = {},
    val onVoice: (Boolean) -> Unit = {},
    val onMusicVolume: (Float) -> Unit = {},
    val onVoiceVolume: (Float) -> Unit = {},
    val onVolumeFinished: () -> Unit = {},
    val onOpenSync: () -> Unit = {},
)

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    sound: SoundSettings = SoundSettings(),
    soundActions: SoundSettingsActions = SoundSettingsActions(),
    versionName: String = BuildConfig.VERSION_NAME,
) {
    AdaptiveBox(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val margin = horizontalMargin()
        Column(Modifier.fillMaxSize()) {
            TopRow(
                modifier = Modifier.padding(start = margin - Spacing.sm, end = margin),
                start = { BackTextButton(stringResource(R.string.action_back), onBack) },
            )
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = margin)
                    .widthIn(max = 640.dp),
            ) {
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.xxl))
                Kicker(stringResource(R.string.settings_theme))
                Spacer(Modifier.height(Spacing.sm))
                Column(Modifier.selectableGroup()) {
                    HorizontalDivider(color = DanceTheme.colors.line)
                    ThemeOption(
                        title = stringResource(R.string.theme_light),
                        description = stringResource(R.string.theme_light_description),
                        selected = themeMode == ThemeMode.LIGHT,
                        onSelect = { onThemeChange(ThemeMode.LIGHT) },
                    )
                    HorizontalDivider(color = DanceTheme.colors.line)
                    ThemeOption(
                        title = stringResource(R.string.theme_dark),
                        description = stringResource(R.string.theme_dark_description),
                        selected = themeMode == ThemeMode.DARK,
                        onSelect = { onThemeChange(ThemeMode.DARK) },
                    )
                    HorizontalDivider(color = DanceTheme.colors.line)
                }
                Spacer(Modifier.height(Spacing.xxxl))
                SoundSection(sound, soundActions)
                Spacer(Modifier.height(Spacing.xxxl))
                Kicker(stringResource(R.string.settings_about))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.settings_version, versionName),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.settings_fonts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DanceTheme.colors.muted,
                )
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

@Composable
private fun ThemeOption(title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(Spacing.xs))
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = DanceTheme.colors.muted)
        }
        Spacer(Modifier.width(Spacing.lg))
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = DanceTheme.colors.brandText,
                unselectedColor = DanceTheme.colors.muted,
            ),
        )
    }
}

/**
 * Sonido: música y voz (interruptor y volumen), "Sincronizar el sonido" y los ajustes guardados
 * de cada salida. Lo mismo que el panel Sonido de la práctica.
 */
@Composable
private fun SoundSection(sound: SoundSettings, actions: SoundSettingsActions) {
    Kicker(stringResource(R.string.settings_sound))
    Spacer(Modifier.height(Spacing.sm))
    HorizontalDivider(color = DanceTheme.colors.line)
    SoundOption(
        title = stringResource(R.string.sound_music),
        description = stringResource(R.string.sound_music_description),
        enabled = sound.mix.music,
        volume = sound.mix.musicVolume,
        onToggle = actions.onMusic,
        onVolume = actions.onMusicVolume,
        onFinished = actions.onVolumeFinished,
    )
    HorizontalDivider(color = DanceTheme.colors.line)
    SoundOption(
        title = stringResource(R.string.sound_voice),
        description = stringResource(R.string.sound_voice_description),
        enabled = sound.mix.voice,
        volume = sound.mix.voiceVolume,
        onToggle = actions.onVoice,
        onVolume = actions.onVoiceVolume,
        onFinished = actions.onVolumeFinished,
    )
    HorizontalDivider(color = DanceTheme.colors.line)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = actions.onOpenSync)
            .padding(vertical = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.sound_sync),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.sound_sync_description),
                style = MaterialTheme.typography.bodyMedium,
                color = DanceTheme.colors.muted,
            )
        }
        Spacer(Modifier.width(Spacing.lg))
        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(22.dp),
        )
    }
    val saved = sound.latencyOffsets.mapNotNull { (key, ms) -> AudioOutput.fromKey(key)?.let { it to ms } }
    if (saved.isNotEmpty()) {
        HorizontalDivider(color = DanceTheme.colors.line)
        Spacer(Modifier.height(Spacing.lg))
        Text(
            text = stringResource(R.string.sound_saved),
            style = MaterialTheme.typography.titleSmall,
            color = DanceTheme.colors.muted,
        )
        Spacer(Modifier.height(Spacing.xs))
        for ((output, ms) in saved.sortedBy { it.first.kind.ordinal }) {
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = outputLabel(output),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.sound_saved_value, ms),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(top = Spacing.md), color = DanceTheme.colors.line)
}

@Composable
private fun SoundOption(
    title: String,
    description: String,
    enabled: Boolean,
    volume: Float,
    onToggle: (Boolean) -> Unit,
    onVolume: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column(Modifier.padding(vertical = Spacing.lg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(Spacing.xs))
                Text(text = description, style = MaterialTheme.typography.bodyMedium, color = DanceTheme.colors.muted)
            }
            Spacer(Modifier.width(Spacing.lg))
            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = DanceTheme.colors.muted,
                    uncheckedTrackColor = MaterialTheme.colorScheme.background,
                    uncheckedBorderColor = DanceTheme.colors.muted,
                ),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            VolumeSlider(
                value = volume,
                onValueChange = onVolume,
                onValueChangeFinished = onFinished,
                label = title,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = DanceTheme.colors.line,
                    activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
                    inactiveTickColor = DanceTheme.colors.muted.copy(alpha = 0.6f),
                    disabledThumbColor = DanceTheme.colors.muted.copy(alpha = 0.6f),
                    disabledActiveTrackColor = DanceTheme.colors.muted.copy(alpha = 0.4f),
                    disabledInactiveTrackColor = DanceTheme.colors.line,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.md))
            Text(
                text = volumeText(volume),
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else DanceTheme.colors.muted,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 56.dp),
            )
        }
    }
}
