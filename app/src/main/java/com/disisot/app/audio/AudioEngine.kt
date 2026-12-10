package com.disisot.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.disisot.app.domain.practice.SoundTimeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tipo de salida de audio, para nombrarla y recordar su ajuste de sincronía. */
enum class OutputKind { PHONE_SPEAKER, WIRED, BLUETOOTH, HDMI, USB, OTHER }

/** La salida por la que suena el audio ahora: su tipo y su nombre (p. ej. el de la bocina Bluetooth). */
data class AudioOutput(val kind: OutputKind, val name: String) {
    /** Con esta clave se guarda el ajuste de sincronía de cada salida. */
    val key: String get() = LatencyOffsets.key(kind.ordinal, if (kind == OutputKind.PHONE_SPEAKER) "" else name)

    companion object {
        // Los tipos nuevos (BLE, eARC) son constantes enteras: compararlas en teléfonos viejos no falla.
        @SuppressLint("InlinedApi")
        fun of(device: AudioDeviceInfo?): AudioOutput {
            val kind = when (device?.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> OutputKind.PHONE_SPEAKER
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputKind.WIRED
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> OutputKind.BLUETOOTH
                AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI_EARC -> OutputKind.HDMI
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputKind.USB
                else -> OutputKind.OTHER
            }
            return AudioOutput(kind, device?.productName?.toString().orEmpty().trim())
        }

        /** La salida de una clave guardada con [key]; null si la clave no se entiende. */
        fun fromKey(key: String): AudioOutput? {
            val separator = key.indexOf(':')
            if (separator <= 0) return null
            val kind = key.substring(0, separator).toIntOrNull()?.let { OutputKind.entries.getOrNull(it) } ?: return null
            return AudioOutput(kind, key.substring(separator + 1))
        }
    }
}

/**
 * La salida de audio de la música: un [AudioTrack] en modo stream que un hilo propio va llenando
 * con lo que arma el [PracticeMixer], unos 60 ms por delante.
 *
 * Para cada bloque calcula en qué instante real se va a oír su primera muestra, con las marcas de
 * tiempo del sistema ([OutputClock]: latencia y deriva) más el ajuste que la persona midió para
 * esta salida. Así cada golpe suena cuando la pantalla muestra su tiempo, también por Bluetooth.
 *
 * Todo lo que cambia desde el hilo principal ([timeline], [settings], [mixer], [offsets]) se
 * lee de campos volátiles con objetos inmutables: el hilo de audio nunca espera un candado.
 */
class AudioEngine(context: Context) {
    private val appContext = context.applicationContext
    val sampleRate: Int = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).takeIf { it in 8_000..192_000 } ?: 48_000

    @Volatile var mixer: PracticeMixer? = null
    @Volatile var timeline: SoundTimeline = SoundTimeline.SILENT
    @Volatile var settings: MixSettings = MixSettings()

    /** Ajuste de sincronía por salida ([AudioOutput.key] → ms que la salida va atrasada). */
    @Volatile var offsets: Map<String, Int> = emptyMap()

    /** Cuánto después de ahora se oye lo próximo que se escriba (ms): el adelanto para arrancar una entrada. */
    @Volatile var startLeadMs: Long = DEFAULT_LEAD_MS
        private set

    private val _output = MutableStateFlow<AudioOutput?>(null)
    val output: StateFlow<AudioOutput?> = _output.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    /** Diferencia entre el reloj de uptime y el de las marcas de audio (normalmente 0). */
    private val uptimeOffsetMs: Double = run {
        val difference = SystemClock.uptimeMillis() - System.nanoTime() / 1e6
        if (kotlin.math.abs(difference) > 2) difference else 0.0
    }

    private val routingListener = AudioRouting.OnRoutingChangedListener { router ->
        _output.value = AudioOutput.of(router.routedDevice)
    }

    /** Arranca la salida (silencio hasta que haya [mixer]). false si el teléfono no la pudo abrir. */
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        val track = track ?: createTrack() ?: return false
        return try {
            track.play()
            running = true
            thread = Thread(::loop, "dance-audio").apply { start() }
            true
        } catch (e: IllegalStateException) {
            Log.w(TAG, "No se pudo reproducir", e)
            false
        }
    }

    /** Detiene la salida y descarta lo que no sonó (la app pasó a segundo plano). */
    @Synchronized
    fun stop() {
        running = false
        thread?.join(STOP_TIMEOUT_MS)
        thread = null
        try {
            track?.pause()
            track?.flush()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "No se pudo detener la salida", e)
        }
    }

    @Synchronized
    fun release() {
        stop()
        track?.let {
            it.removeOnRoutingChangedListener(routingListener)
            it.release()
        }
        track = null
    }

    private fun createTrack(): AudioTrack? = try {
        val minBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val bytes = maxOf(minBytes, sampleRate * BUFFER_MS / 1_000 * FRAME_BYTES)
        AudioTrack.Builder()
            .setAudioAttributes(ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(bytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .takeIf { it.state == AudioTrack.STATE_INITIALIZED }
            ?.also {
                it.addOnRoutingChangedListener(routingListener, mainHandler)
                track = it
                Log.i(TAG, "Salida de audio: $sampleRate Hz, búfer ${it.bufferSizeInFrames} cuadros")
            }
    } catch (e: Exception) {
        Log.w(TAG, "No se pudo abrir la salida de audio", e)
        null
    }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val track = track ?: return
        val buffer = FloatArray(BLOCK * 2)
        val clock = OutputClock(sampleRate)
        val timestamp = AudioTimestamp()
        val nsPerFrame = 1e9 / sampleRate
        var written = 0L
        var lastPollNs = 0L
        var lastLogNs = 0L
        while (running) {
            val nowNs = System.nanoTime()
            if (nowNs - lastPollNs >= POLL_NS) {
                lastPollNs = nowNs
                if (track.getTimestamp(timestamp)) clock.onTimestamp(timestamp.framePosition, timestamp.nanoTime)
                if (_output.value == null) track.routedDevice?.let { _output.value = AudioOutput.of(it) }
            }
            val presentNs = if (clock.isReady) {
                clock.presentationNs(written)
            } else {
                // Sin marcas todavía: lo que falta por sonar en el búfer, sin la latencia del equipo.
                nowNs + (written - (track.playbackHeadPosition.toLong() and 0xFFFFFFFFL)) * nsPerFrame
            }
            val offsetMs = _output.value?.let { offsets[it.key] } ?: 0
            val realMs = presentNs / 1e6 + uptimeOffsetMs + offsetMs
            startLeadMs = ((presentNs - nowNs) / 1e6 + offsetMs + LEAD_MARGIN_MS).toLong().coerceIn(0L, MAX_LEAD_MS)

            val current = mixer
            if (current != null) {
                current.render(buffer, BLOCK, timeline, realMs, settings)
            } else {
                buffer.fill(0f)
            }
            val result = track.write(buffer, 0, BLOCK * 2, AudioTrack.WRITE_BLOCKING)
            if (result < 0) {
                Log.w(TAG, "Error al escribir el audio: $result")
                running = false
                break
            }
            written += result / 2
            if (nowNs - lastLogNs >= LOG_NS) {
                lastLogNs = nowNs
                Log.i(
                    TAG,
                    "adelanto ${startLeadMs} ms, ajuste $offsetMs ms, deriva ${"%.0f".format(clock.driftPpm)} ppm, " +
                        "cortes ${track.underrunCount}, salida ${_output.value}",
                )
            }
        }
    }

    companion object {
        private const val TAG = "DanceAudio"
        const val BLOCK = 256
        private const val FRAME_BYTES = 8 // estéreo flotante
        /** Búfer de la salida: suficiente para que el audio no se corte aunque la cámara cargue el procesador. */
        private const val BUFFER_MS = 60
        private const val POLL_NS = 500_000_000L
        private const val LOG_NS = 10_000_000_000L
        private const val LEAD_MARGIN_MS = 25.0
        private const val DEFAULT_LEAD_MS = 150L
        private const val MAX_LEAD_MS = 600L
        private const val STOP_TIMEOUT_MS = 500L

        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
}
