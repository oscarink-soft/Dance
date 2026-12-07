package com.disisot.app.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.disisot.app.audio.MixSettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSoundPreferencesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    /** Abre el archivo de ajustes como lo haría la app al volver a abrirse. */
    private fun open(file: File): DataStoreSoundPreferences {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scopes += it }
        return DataStoreSoundPreferences(PreferenceDataStoreFactory.create(scope = scope) { file })
    }

    @After
    fun close() = scopes.forEach { it.cancel() }

    @Test
    fun `sin nada guardado suena todo al volumen por defecto`() = runBlocking {
        val settings = open(File(folder.root, "a.preferences_pb")).settings.first()
        assertEquals(SoundSettings(MixSettings(), emptyMap()), settings)
    }

    @Test
    fun `guarda musica voz volumenes y la sincronia de cada salida`() = runBlocking {
        val file = File(folder.root, "b.preferences_pb")
        val preferences = open(file)
        preferences.setMusic(false)
        preferences.setVoice(true)
        preferences.setMusicVolume(0.4f)
        preferences.setVoiceVolume(1.7f) // se limita a 1
        preferences.setLatencyOffset("2:JBL Flip 5", 180)
        preferences.setLatencyOffset("0:", 20)
        preferences.setLatencyOffset("3:TV Sala", 9_000) // se limita al máximo
        scopes.first().cancel()

        val reopened = open(file).settings.first()
        assertEquals(MixSettings(music = false, voice = true, musicVolume = 0.4f, voiceVolume = 1f), reopened.mix)
        assertEquals(mapOf("2:JBL Flip 5" to 180, "0:" to 20, "3:TV Sala" to 500), reopened.latencyOffsets)
    }
}
