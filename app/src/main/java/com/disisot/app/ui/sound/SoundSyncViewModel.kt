package com.disisot.app.ui.sound

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.disisot.app.audio.AudioOutput
import com.disisot.app.audio.CalibrationSound
import com.disisot.app.audio.LatencyCalibration
import com.disisot.app.audio.LatencyOffsets
import com.disisot.app.audio.OutputKind
import com.disisot.app.data.settings.SoundPreferences
import com.disisot.app.ui.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SyncStep {
    /** Explicación y botón para empezar. */
    INTRO,

    /** Suena la clave y la persona toca con cada golpe. */
    LISTENING,

    /** Ya se midió y se guardó; la clave sigue sonando con un destello para el ajuste fino. */
    RESULT,

    /** Los toques fueron muy disparejos: hay que repetir. */
    UNEVEN,

    /** No se pudo abrir la salida de audio. */
    UNAVAILABLE,
}

data class SoundSyncUiState(
    val step: SyncStep = SyncStep.INTRO,
    /** Salida por la que suena ahora; null mientras se abre. */
    val output: AudioOutput? = null,
    /** Ajuste guardado para esta salida: ms que va atrasada. */
    val offsetMs: Int = 0,
    val taps: Int = 0,
    val totalTaps: Int = LatencyCalibration.TAPS,
    /** Instante (uptime) en que se oye la primera clave; las demás, cada [LatencyCalibration.PERIOD_MS]. */
    val firstBeatMs: Long = 0L,
)

/**
 * "Sincronizar el sonido": mide cuánto tarda en oírse el audio por la salida actual (bocina del
 * teléfono, Bluetooth, tele…) y lo guarda para esa salida.
 *
 * 1. Suena la clave cada 0.8 s y la persona toca la pantalla (u OK en el control) con cada golpe.
 * 2. Tras 16 toques, [LatencyCalibration] calcula el atraso y se guarda al instante.
 * 3. La clave sigue sonando con un círculo que destella en cada golpe: si no coinciden, se ajusta
 *    de 10 en 10 ms. Eso compensa también lo que tarda la pantalla en mostrar la imagen.
 */
class SoundSyncViewModel(
    private val sound: CalibrationSound,
    private val preferences: SoundPreferences,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) : ViewModel() {
    private val _state = MutableStateFlow(SoundSyncUiState())
    val state: StateFlow<SoundSyncUiState> = _state.asStateFlow()

    private var offsets: Map<String, Int> = emptyMap()
    private val taps = ArrayList<Long>()

    /** Ajustes que se están guardando: mientras tanto manda el valor local, no el de DataStore. */
    private var pendingSaves = 0

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                if (pendingSaves > 0) return@collect
                offsets = settings.latencyOffsets
                sound.setLatencyOffsets(offsets)
                _state.update { it.copy(offsetMs = offsets[outputKey()] ?: 0) }
            }
        }
        viewModelScope.launch {
            sound.output.collect { output ->
                val previous = _state.value.output
                _state.update { it.copy(output = output, offsetMs = offsets[(output ?: PHONE).key] ?: 0) }
                // Cambió la salida a mitad de la medición (se conectaron audífonos): empezar de nuevo.
                if (previous != null && output != previous && _state.value.step == SyncStep.LISTENING) {
                    sound.silence()
                    _state.update { it.copy(step = SyncStep.INTRO, taps = 0) }
                }
            }
        }
    }

    /** La pantalla se ve. */
    fun onStart() {
        if (!sound.start()) {
            _state.update { it.copy(step = SyncStep.UNAVAILABLE) }
            return
        }
        when (_state.value.step) {
            SyncStep.RESULT -> play()
            // La salida ya abre (se conectó algo, o se liberó): se puede empezar.
            SyncStep.UNAVAILABLE -> _state.update { it.copy(step = SyncStep.INTRO) }
            else -> Unit
        }
    }

    /** La pantalla dejó de verse. */
    fun onStop() {
        sound.stop()
        if (_state.value.step == SyncStep.LISTENING) _state.update { it.copy(step = SyncStep.INTRO, taps = 0) }
    }

    fun begin() {
        if (_state.value.step == SyncStep.UNAVAILABLE) return
        taps.clear()
        play()
        _state.update { it.copy(step = SyncStep.LISTENING, taps = 0) }
    }

    /** Un toque o un OK, con el instante del evento (uptime). */
    fun onTap(timeMs: Long) {
        val current = _state.value
        if (current.step != SyncStep.LISTENING) return
        // Antes de la primera clave no hay a qué seguir.
        if (timeMs < current.firstBeatMs - EARLY_TAP_MS) return
        taps += timeMs
        _state.update { it.copy(taps = taps.size) }
        if (taps.size >= LatencyCalibration.TAPS) finish()
    }

    /** Ajuste fino: [deltaMs] más de compensación (el sonido se adelanta). */
    fun adjust(deltaMs: Int) {
        if (_state.value.step != SyncStep.RESULT) return
        save(LatencyOffsets.clamp(_state.value.offsetMs + deltaMs))
    }

    private fun finish() {
        when (val result = LatencyCalibration.analyze(taps, _state.value.firstBeatMs.toDouble())) {
            is LatencyCalibration.Result.Measured -> {
                save(LatencyOffsets.clamp(_state.value.offsetMs + result.offsetMs))
                _state.update { it.copy(step = SyncStep.RESULT) }
            }
            is LatencyCalibration.Result.Uneven -> {
                sound.silence()
                _state.update { it.copy(step = SyncStep.UNEVEN) }
            }
        }
    }

    private fun play() {
        val first = clock() + sound.startLeadMs + LEAD_IN_MS
        sound.play(first)
        _state.update { it.copy(firstBeatMs = first) }
    }

    private fun save(value: Int) {
        val key = outputKey()
        offsets = offsets + (key to value)
        // Se aplica al instante; DataStore lo guarda después.
        sound.setLatencyOffsets(offsets)
        _state.update { it.copy(offsetMs = value) }
        pendingSaves++
        viewModelScope.launch {
            try {
                preferences.setLatencyOffset(key, value)
            } finally {
                pendingSaves--
            }
        }
    }

    private fun outputKey(): String = (_state.value.output ?: PHONE).key

    override fun onCleared() {
        sound.close()
    }

    companion object {
        /** Un respiro antes de la primera clave, para prepararse. */
        const val LEAD_IN_MS = 600L

        /** Un toque hasta 200 ms antes de la primera clave ya cuenta (algunos se adelantan). */
        private const val EARLY_TAP_MS = 200L

        private val PHONE = AudioOutput(OutputKind.PHONE_SPEAKER, "")

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                SoundSyncViewModel(container.createCalibrationSound(), container.soundPreferences)
            }
        }
    }
}
