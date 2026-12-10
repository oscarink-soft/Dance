package com.disisot.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.audio.MixSettings
import com.disisot.app.data.settings.SoundPreferences
import com.disisot.app.data.settings.SoundSettings
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.data.settings.ThemePreferences
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: ThemePreferences,
    private val soundPreferences: SoundPreferences,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.LIGHT)

    /** Volúmenes que se están moviendo y aún no se guardan (null: no se mueve ninguno). */
    private val draft = MutableStateFlow<MixSettings?>(null)

    /** Lo guardado, con encima lo que se está moviendo. */
    val sound: StateFlow<SoundSettings> = combine(soundPreferences.settings, draft) { saved, moving ->
        if (moving == null) saved else saved.copy(mix = moving)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundSettings())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setMusic(enabled: Boolean) {
        draft.update { it?.copy(music = enabled) }
        viewModelScope.launch { soundPreferences.setMusic(enabled) }
    }

    fun setVoice(enabled: Boolean) {
        draft.update { it?.copy(voice = enabled) }
        viewModelScope.launch { soundPreferences.setVoice(enabled) }
    }

    /** Mientras se arrastra solo cambia en pantalla; se guarda al soltar ([onVolumeFinished]). */
    fun setMusicVolume(volume: Float) = move { it.copy(musicVolume = volume.coerceIn(0f, 1f)) }

    fun setVoiceVolume(volume: Float) = move { it.copy(voiceVolume = volume.coerceIn(0f, 1f)) }

    fun onVolumeFinished() {
        val moved = draft.value ?: return
        viewModelScope.launch {
            soundPreferences.setMusicVolume(moved.musicVolume)
            soundPreferences.setVoiceVolume(moved.voiceVolume)
            // Solo si no se volvió a mover mientras se guardaba.
            draft.compareAndSet(moved, null)
        }
    }

    private inline fun move(change: (MixSettings) -> MixSettings) {
        draft.value = change(draft.value ?: sound.value.mix)
    }

    /** Al salir con un volumen a medio mover (en la tele no hay "soltar"), se guarda igual. */
    fun onLeave() = onVolumeFinished()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                SettingsViewModel(container.themePreferences, container.soundPreferences)
            }
        }
    }
}
