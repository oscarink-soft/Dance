package com.disisot.app.ui.settings

import com.disisot.app.audio.MixSettings
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.data.settings.ThemePreferences
import com.disisot.app.testing.FakeSoundPreferences
import com.disisot.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class FakeThemePreferences : ThemePreferences {
        override val themeMode = MutableStateFlow(ThemeMode.LIGHT)
        override suspend fun setThemeMode(mode: ThemeMode) {
            themeMode.value = mode
        }
    }

    private val sound = FakeSoundPreferences()

    @Test
    fun `el tema claro es el predeterminado y se puede cambiar a oscuro`() = runTest(mainDispatcher.dispatcher) {
        val preferences = FakeThemePreferences()
        val viewModel = SettingsViewModel(preferences, sound)
        backgroundScope.launch { viewModel.themeMode.collect {} }

        assertEquals(ThemeMode.LIGHT, viewModel.themeMode.value)
        viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, preferences.themeMode.value)
        assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
    }

    @Test
    fun `musica y voz se encienden y apagan y se guardan al instante`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = SettingsViewModel(FakeThemePreferences(), sound)
        backgroundScope.launch { viewModel.sound.collect {} }
        assertEquals(MixSettings(), viewModel.sound.value.mix)

        viewModel.setMusic(false)
        viewModel.setVoice(false)

        assertFalse(sound.settings.value.mix.music)
        assertFalse(sound.settings.value.mix.voice)
        assertFalse(viewModel.sound.value.mix.music)
        assertFalse(viewModel.sound.value.mix.voice)
    }

    @Test
    fun `el volumen cambia en pantalla al arrastrar y se guarda al soltar`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = SettingsViewModel(FakeThemePreferences(), sound)
        backgroundScope.launch { viewModel.sound.collect {} }

        viewModel.setMusicVolume(0.5f)
        viewModel.setMusicVolume(0.3f)
        viewModel.setVoiceVolume(1.4f)
        assertEquals(0.3f, viewModel.sound.value.mix.musicVolume)
        assertEquals("se limita a 100 %", 1f, viewModel.sound.value.mix.voiceVolume)
        assertEquals("aun no se guarda", 0, sound.writes)

        // Un interruptor a mitad del arrastre no pierde el volumen que se mueve.
        viewModel.setVoice(false)
        assertEquals(0.3f, viewModel.sound.value.mix.musicVolume)
        assertFalse(viewModel.sound.value.mix.voice)

        viewModel.onVolumeFinished()
        assertEquals(0.3f, sound.settings.value.mix.musicVolume)
        assertEquals(1f, sound.settings.value.mix.voiceVolume)
        assertEquals(0.3f, viewModel.sound.value.mix.musicVolume)
    }

    @Test
    fun `al salir con un volumen a medio mover se guarda igual`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = SettingsViewModel(FakeThemePreferences(), sound)
        backgroundScope.launch { viewModel.sound.collect {} }

        viewModel.onLeave()
        assertEquals("sin cambios no escribe", 0, sound.writes)

        viewModel.setVoiceVolume(0.6f)
        viewModel.onLeave()
        assertEquals(0.6f, sound.settings.value.mix.voiceVolume)
        assertTrue(sound.writes > 0)
    }

    @Test
    fun `muestra los ajustes de sincronia guardados`() = runTest(mainDispatcher.dispatcher) {
        val viewModel = SettingsViewModel(FakeThemePreferences(), sound)
        backgroundScope.launch { viewModel.sound.collect {} }
        sound.setLatencyOffset("2:JBL Flip 5", 180)
        assertEquals(mapOf("2:JBL Flip 5" to 180), viewModel.sound.value.latencyOffsets)
    }
}
