package com.disisot.app.testing

import com.disisot.app.audio.MixSettings
import com.disisot.app.data.settings.SoundPreferences
import com.disisot.app.data.settings.SoundSettings
import kotlinx.coroutines.flow.MutableStateFlow

/** Preferencias de sonido en memoria: cada cambio se publica al instante. */
class FakeSoundPreferences(initial: SoundSettings = SoundSettings()) : SoundPreferences {
    override val settings = MutableStateFlow(initial)

    /** Cuántas veces se guardó algo. */
    var writes = 0
        private set

    private fun change(transform: (MixSettings) -> MixSettings) {
        writes++
        settings.value = settings.value.copy(mix = transform(settings.value.mix))
    }

    override suspend fun setMusic(enabled: Boolean) = change { it.copy(music = enabled) }
    override suspend fun setVoice(enabled: Boolean) = change { it.copy(voice = enabled) }
    override suspend fun setMusicVolume(volume: Float) = change { it.copy(musicVolume = volume) }
    override suspend fun setVoiceVolume(volume: Float) = change { it.copy(voiceVolume = volume) }
    override suspend fun setLatencyOffset(outputKey: String, offsetMs: Int) {
        writes++
        settings.value = settings.value.copy(latencyOffsets = settings.value.latencyOffsets + (outputKey to offsetMs))
    }
}
