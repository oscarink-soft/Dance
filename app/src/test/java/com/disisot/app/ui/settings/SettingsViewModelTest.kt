package com.disisot.app.ui.settings

import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.data.settings.ThemePreferences
import com.disisot.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

    @Test
    fun `el tema claro es el predeterminado y se puede cambiar a oscuro`() = runTest(mainDispatcher.dispatcher) {
        val preferences = FakeThemePreferences()
        val viewModel = SettingsViewModel(preferences)
        backgroundScope.launch { viewModel.themeMode.collect {} }

        assertEquals(ThemeMode.LIGHT, viewModel.themeMode.value)
        viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, preferences.themeMode.value)
        assertEquals(ThemeMode.DARK, viewModel.themeMode.value)
    }
}
