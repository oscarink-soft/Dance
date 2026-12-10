package com.disisot.app.ui.sound

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.audio.AudioOutput
import com.disisot.app.audio.CalibrationSound
import com.disisot.app.audio.LatencyCalibration
import com.disisot.app.audio.LatencyOffsets
import com.disisot.app.audio.OutputKind
import com.disisot.app.data.settings.SoundSettings
import com.disisot.app.testing.FakeSoundPreferences
import com.disisot.app.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SoundSyncViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class FakeCalibrationSound : CalibrationSound {
        override val output = MutableStateFlow<AudioOutput?>(PHONE)
        override val startLeadMs = 60L
        var offsets: Map<String, Int> = emptyMap()
        var opens = true
        val played = mutableListOf<Long>()
        var silenced = 0
        var stopped = 0
        var closed = false

        override fun setLatencyOffsets(offsets: Map<String, Int>) {
            this.offsets = offsets
        }
        override fun start(): Boolean = opens
        override fun play(firstBeatMs: Long) {
            played += firstBeatMs
        }
        override fun silence() {
            silenced++
        }
        override fun stop() {
            stopped++
        }
        override fun close() {
            closed = true
        }
    }

    private val sound = FakeCalibrationSound()
    private var now = 1_000L

    private fun newViewModel(preferences: FakeSoundPreferences = FakeSoundPreferences()) =
        SoundSyncViewModel(sound, preferences, clock = { now })

    /** Los 16 toques, cada uno [lateMs] después de la clave (más un vaivén de ±[wobbleMs]). */
    private fun SoundSyncViewModel.tapAll(lateMs: Long, wobbleMs: Long = 0) {
        val first = state.value.firstBeatMs
        repeat(LatencyCalibration.TAPS) { k ->
            val wobble = if (k % 2 == 0) wobbleMs else -wobbleMs
            onTap(first + (k * LatencyCalibration.PERIOD_MS).toLong() + lateMs + wobble)
        }
    }

    @Test
    fun `mide el atraso de la bocina, lo guarda para esa salida y lo aplica al instante`() {
        val preferences = FakeSoundPreferences()
        val viewModel = newViewModel(preferences)
        viewModel.onStart()
        assertEquals(SyncStep.INTRO, viewModel.state.value.step)

        viewModel.begin()
        assertEquals(SyncStep.LISTENING, viewModel.state.value.step)
        assertEquals("la primera clave suena tras un respiro", listOf(1_000L + 60 + SoundSyncViewModel.LEAD_IN_MS), sound.played)
        assertEquals(sound.played.single(), viewModel.state.value.firstBeatMs)

        viewModel.tapAll(lateMs = 180, wobbleMs = 15)

        val state = viewModel.state.value
        assertEquals(SyncStep.RESULT, state.step)
        assertEquals(LatencyCalibration.TAPS, state.taps)
        assertEquals(180, state.offsetMs)
        assertEquals(mapOf(PHONE.key to 180), preferences.settings.value.latencyOffsets)
        assertEquals(mapOf(PHONE.key to 180), sound.offsets)
        assertEquals("la clave sigue sonando para el ajuste fino", 0, sound.silenced)
    }

    @Test
    fun `la medicion se suma a lo que ya se compensaba`() {
        val viewModel = newViewModel(FakeSoundPreferences(SoundSettings(latencyOffsets = mapOf(PHONE.key to 100))))
        assertEquals(100, viewModel.state.value.offsetMs)
        assertEquals("se compensa desde el principio", mapOf(PHONE.key to 100), sound.offsets)

        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = 50)

        assertEquals(150, viewModel.state.value.offsetMs)
    }

    @Test
    fun `si la salida va adelantada el ajuste es negativo`() {
        val viewModel = newViewModel()
        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = -40)

        assertEquals(SyncStep.RESULT, viewModel.state.value.step)
        assertEquals(-40, viewModel.state.value.offsetMs)
    }

    @Test
    fun `toques disparejos piden repetir sin guardar nada`() {
        val preferences = FakeSoundPreferences()
        val viewModel = newViewModel(preferences)
        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = 150, wobbleMs = 150)

        assertEquals(SyncStep.UNEVEN, viewModel.state.value.step)
        assertEquals(1, sound.silenced)
        assertTrue(preferences.settings.value.latencyOffsets.isEmpty())

        viewModel.begin()
        assertEquals(SyncStep.LISTENING, viewModel.state.value.step)
        assertEquals(0, viewModel.state.value.taps)
        assertEquals(2, sound.played.size)
    }

    @Test
    fun `los toques muy antes de la primera clave no cuentan`() {
        val viewModel = newViewModel()
        viewModel.onStart()
        viewModel.begin()
        viewModel.onTap(viewModel.state.value.firstBeatMs - 500)
        assertEquals(0, viewModel.state.value.taps)
        viewModel.onTap(viewModel.state.value.firstBeatMs - 100)
        assertEquals("algunos se adelantan un poco", 1, viewModel.state.value.taps)
    }

    @Test
    fun `el ajuste fino va de 10 en 10, se guarda y respeta los limites`() {
        val preferences = FakeSoundPreferences()
        val viewModel = newViewModel(preferences)
        viewModel.adjust(LatencyOffsets.STEP_MS)
        assertEquals("antes de medir no hace nada", 0, viewModel.state.value.offsetMs)

        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = 180)
        viewModel.adjust(LatencyOffsets.STEP_MS)
        assertEquals(190, viewModel.state.value.offsetMs)
        viewModel.adjust(-LatencyOffsets.STEP_MS)
        viewModel.adjust(-LatencyOffsets.STEP_MS)
        assertEquals(170, viewModel.state.value.offsetMs)
        assertEquals(170, preferences.settings.value.latencyOffsets[PHONE.key])
        assertEquals(170, sound.offsets[PHONE.key])

        repeat(100) { viewModel.adjust(LatencyOffsets.STEP_MS) }
        assertEquals(LatencyOffsets.MAX_MS, viewModel.state.value.offsetMs)
    }

    @Test
    fun `un valor viejo de DataStore mientras se guarda no pisa el ajuste`() {
        val release = CompletableDeferred<Unit>()
        val slow = SlowPreferences(release)
        val viewModel = SoundSyncViewModel(sound, slow, clock = { now })
        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = 180)
        assertEquals(180, viewModel.state.value.offsetMs)

        // Mientras se guarda llega otro cambio (el volumen, desde otra pantalla) con el ajuste viejo.
        slow.settings.value = slow.settings.value.copy(mix = slow.settings.value.mix.copy(music = false))
        assertEquals(180, viewModel.state.value.offsetMs)
        assertEquals(180, sound.offsets[PHONE.key])

        release.complete(Unit)
        assertEquals(180, viewModel.state.value.offsetMs)
        assertEquals(180, slow.settings.value.latencyOffsets[PHONE.key])
    }

    @Test
    fun `si cambia la salida a mitad de la medicion vuelve a empezar con el ajuste de la nueva`() {
        val bluetooth = AudioOutput(OutputKind.BLUETOOTH, "JBL Flip 5")
        val viewModel = newViewModel(FakeSoundPreferences(SoundSettings(latencyOffsets = mapOf(bluetooth.key to 220))))
        viewModel.onStart()
        viewModel.begin()
        val first = viewModel.state.value.firstBeatMs
        repeat(3) { viewModel.onTap(first + it * 800L) }

        sound.output.value = bluetooth

        val state = viewModel.state.value
        assertEquals(SyncStep.INTRO, state.step)
        assertEquals(0, state.taps)
        assertEquals(bluetooth, state.output)
        assertEquals(220, state.offsetMs)
        assertEquals(1, sound.silenced)
    }

    @Test
    fun `sin salida de audio avisa, y se puede seguir cuando vuelve`() {
        sound.opens = false
        val viewModel = newViewModel()
        viewModel.onStart()
        assertEquals(SyncStep.UNAVAILABLE, viewModel.state.value.step)
        viewModel.begin()
        assertTrue(sound.played.isEmpty())

        viewModel.onStop()
        sound.opens = true
        viewModel.onStart()
        assertEquals(SyncStep.INTRO, viewModel.state.value.step)
    }

    @Test
    fun `al dejar de verse se detiene y al volver al resultado la clave suena otra vez`() {
        val viewModel = newViewModel()
        viewModel.onStart()
        viewModel.begin()
        viewModel.onStop()
        assertEquals("a mitad de la medicion se empieza de nuevo", SyncStep.INTRO, viewModel.state.value.step)
        assertEquals(1, sound.stopped)

        viewModel.onStart()
        viewModel.begin()
        viewModel.tapAll(lateMs = 100)
        viewModel.onStop()
        assertEquals(SyncStep.RESULT, viewModel.state.value.step)
        viewModel.onStart()
        assertEquals(3, sound.played.size)
        assertEquals(sound.played.last(), viewModel.state.value.firstBeatMs)
    }

    @Test
    fun `al cerrarse libera el sonido`() {
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { newViewModel() } }
        ViewModelProvider.create(store, factory)[SoundSyncViewModel::class]
        assertFalse(sound.closed)
        store.clear()
        assertTrue(sound.closed)
    }

    /** Guarda el ajuste solo cuando se le indica: mientras, se puede publicar un valor viejo. */
    private class SlowPreferences(private val release: CompletableDeferred<Unit>) :
        com.disisot.app.data.settings.SoundPreferences {
        private val inner = FakeSoundPreferences()
        override val settings = inner.settings
        override suspend fun setMusic(enabled: Boolean) = inner.setMusic(enabled)
        override suspend fun setVoice(enabled: Boolean) = inner.setVoice(enabled)
        override suspend fun setMusicVolume(volume: Float) = inner.setMusicVolume(volume)
        override suspend fun setVoiceVolume(volume: Float) = inner.setVoiceVolume(volume)
        override suspend fun setLatencyOffset(outputKey: String, offsetMs: Int) {
            release.await()
            inner.setLatencyOffset(outputKey, offsetMs)
        }
    }

    private companion object {
        val PHONE = AudioOutput(OutputKind.PHONE_SPEAKER, "")
    }
}
