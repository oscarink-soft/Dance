package com.disisot.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.disisot.app.audio.LatencyOffsets
import com.disisot.app.audio.MixSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Lo que la persona eligió del sonido: música y voz, sus volúmenes y la sincronía de cada salida. */
data class SoundSettings(
    val mix: MixSettings = MixSettings(),
    /** [com.disisot.app.audio.AudioOutput.key] → ms que esa salida va atrasada. */
    val latencyOffsets: Map<String, Int> = emptyMap(),
)

interface SoundPreferences {
    val settings: Flow<SoundSettings>
    suspend fun setMusic(enabled: Boolean)
    suspend fun setVoice(enabled: Boolean)
    suspend fun setMusicVolume(volume: Float)
    suspend fun setVoiceVolume(volume: Float)
    suspend fun setLatencyOffset(outputKey: String, offsetMs: Int)
}

class DataStoreSoundPreferences(private val dataStore: DataStore<Preferences>) : SoundPreferences {

    override val settings: Flow<SoundSettings> = dataStore.data.map { prefs ->
        val offsets = prefs.asMap().mapNotNull { (key, value) ->
            if (key.name.startsWith(LATENCY_PREFIX) && value is Int) key.name.removePrefix(LATENCY_PREFIX) to value else null
        }.toMap()
        SoundSettings(
            mix = MixSettings(
                music = prefs[MUSIC] ?: true,
                voice = prefs[VOICE] ?: true,
                musicVolume = prefs[MUSIC_VOLUME] ?: MixSettings.DEFAULT_MUSIC_VOLUME,
                voiceVolume = prefs[VOICE_VOLUME] ?: MixSettings.DEFAULT_VOICE_VOLUME,
            ),
            latencyOffsets = offsets,
        )
    }.distinctUntilChanged()

    override suspend fun setMusic(enabled: Boolean) {
        dataStore.edit { it[MUSIC] = enabled }
    }

    override suspend fun setVoice(enabled: Boolean) {
        dataStore.edit { it[VOICE] = enabled }
    }

    override suspend fun setMusicVolume(volume: Float) {
        dataStore.edit { it[MUSIC_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    override suspend fun setVoiceVolume(volume: Float) {
        dataStore.edit { it[VOICE_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    override suspend fun setLatencyOffset(outputKey: String, offsetMs: Int) {
        dataStore.edit { it[intPreferencesKey(LATENCY_PREFIX + outputKey)] = LatencyOffsets.clamp(offsetMs) }
    }

    private companion object {
        val MUSIC = booleanPreferencesKey("sound_music")
        val VOICE = booleanPreferencesKey("sound_voice")
        val MUSIC_VOLUME = floatPreferencesKey("sound_music_volume")
        val VOICE_VOLUME = floatPreferencesKey("sound_voice_volume")
        const val LATENCY_PREFIX = "sound_latency:"
    }
}
