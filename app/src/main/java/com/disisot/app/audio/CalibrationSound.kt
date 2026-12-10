package com.disisot.app.audio

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import com.disisot.app.domain.practice.SoundTimeline
import kotlinx.coroutines.flow.StateFlow

/**
 * El sonido de "Sincronizar el sonido": la clave en cada tiempo, por la misma salida de audio y
 * con el mismo cálculo de sincronía que la práctica ([AudioEngine]). La interfaz permite probar
 * la pantalla sin audio.
 */
interface CalibrationSound : AutoCloseable {
    /** Salida por la que suena (null hasta que se abre). */
    val output: StateFlow<AudioOutput?>

    /** Cuánto después de ahora puede oírse el primer golpe (ms). */
    val startLeadMs: Long

    fun setLatencyOffsets(offsets: Map<String, Int>)

    /** Abre la salida de audio; false si el teléfono no pudo. */
    fun start(): Boolean

    /** La clave suena en cada tiempo; el primero se oye en [firstBeatMs] (reloj de uptime). */
    fun play(firstBeatMs: Long)

    /** Deja de tocar la clave (la salida sigue abierta). */
    fun silence()

    /** La pantalla dejó de verse: se suelta la salida. */
    fun stop()
}

class StreamCalibrationSound(context: Context) : CalibrationSound {
    private val engine = AudioEngine(context.applicationContext)
    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioEngine.ATTRIBUTES)
        .build()
    private var generation = 0

    init {
        val bank = SoundBank.build(engine.sampleRate, LatencyCalibration.PATTERN, words = null)
        engine.mixer = PracticeMixer(bank, LatencyCalibration.PATTERN, LatencyCalibration.BPM, countsPerCycle = 1)
        engine.settings = MixSettings(music = true, voice = false, musicVolume = 0.9f)
    }

    override val output: StateFlow<AudioOutput?> get() = engine.output
    override val startLeadMs: Long get() = engine.startLeadMs

    override fun setLatencyOffsets(offsets: Map<String, Int>) {
        engine.offsets = offsets
    }

    override fun start(): Boolean = engine.start()

    override fun play(firstBeatMs: Long) {
        // Pausa la música de otras apps mientras se mide.
        audioManager.requestAudioFocus(focusRequest)
        engine.timeline = SoundTimeline(generation = ++generation, running = true, anchorRealMs = firstBeatMs)
    }

    override fun silence() {
        engine.timeline = engine.timeline.copy(running = false)
    }

    override fun stop() {
        silence()
        engine.stop()
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    override fun close() {
        stop()
        engine.release()
    }
}
