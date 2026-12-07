package com.disisot.app.audio

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.disisot.app.domain.practice.SoundTimeline
import com.disisot.app.domain.rhythm.LessonRhythm
import com.disisot.app.domain.rhythm.RhythmPatterns
import java.util.concurrent.Executors

/** El sonido de la práctica: ritmo y cuenta. La interfaz permite probar el ViewModel sin audio. */
interface PracticeAudio : AutoCloseable {
    /** true cuando la música puede sonar: la salida de audio funciona y los instrumentos están listos. */
    val musicReady: Boolean

    /** Cuánto después de ahora conviene arrancar una entrada para que su primer golpe se oiga (ms). */
    val startLeadMs: Long

    /** Se llama (en el hilo principal) si una llamada u otra app se queda con el audio. */
    var onInterrupted: (() -> Unit)?

    /** Prepara el ritmo de la lección y la voz, en segundo plano. */
    fun prepare(rhythm: LessonRhythm, bpm: Int, countsPerCycle: Int)

    fun setSettings(settings: MixSettings)

    /** Ajuste de sincronía de cada salida, medido en "Sincronizar el sonido". */
    fun setLatencyOffsets(offsets: Map<String, Int>)

    /**
     * En cada cuadro de pantalla: el reloj de la sesión y, por si la salida de música no funciona,
     * el número que toca decir ahora (o null).
     */
    fun update(timeline: SoundTimeline, cue: Int?)

    /** La pantalla de práctica se ve. */
    fun start()

    /** La pantalla dejó de verse: se suelta la salida de audio. */
    fun stop()
}

/**
 * La práctica con música: [AudioEngine] toca el ritmo y la cuenta mezclados en una sola salida,
 * sincronizados con el reloj de la sesión. Si el teléfono no puede abrir esa salida, la cuenta
 * suena como antes, suelta ([CountVoice]), y sin música.
 *
 * Pide el foco de audio al empezar a sonar (Spotify u otra app se pausan) y avisa si lo pierde por
 * una llamada u otra app, para pausar la práctica.
 */
class StreamPracticeAudio(context: Context) : PracticeAudio {
    private val appContext = context.applicationContext
    private val engine = AudioEngine(appContext)
    private val words = VoiceWords(appContext)
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "dance-sound-prep") }
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var fallback: CountVoice? = null
    @Volatile private var ready = false
    private var settings = MixSettings()
    private var hasFocus = false

    override var onInterrupted: (() -> Unit)? = null

    override val musicReady: Boolean get() = ready && fallback == null
    override val startLeadMs: Long get() = if (fallback == null) engine.startLeadMs else 0L

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioEngine.ATTRIBUTES)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener({ change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    hasFocus = false
                    onInterrupted?.invoke()
                }
                // Un aviso corto (navegación): el sistema baja nuestro volumen solo.
                else -> Unit
            }
        }, mainHandler)
        .build()

    override fun prepare(rhythm: LessonRhythm, bpm: Int, countsPerCycle: Int) {
        executor.execute {
            try {
                val pattern = RhythmPatterns.forRhythm(rhythm)
                // Primero el ritmo con la cuenta en clic: listo en milisegundos.
                val bank = SoundBank.build(engine.sampleRate, pattern, words = null)
                engine.mixer = PracticeMixer(bank, pattern, bpm, countsPerCycle)
                ready = true
                // Después la voz (la primera vez el teléfono tarda unos segundos en sintetizarla).
                val spoken = words.files()?.mapNotNull { Samples.voiceWord(it.readBytes(), engine.sampleRate) }
                if (!spoken.isNullOrEmpty()) bank.setWords(spoken)
                Log.i(TAG, if (spoken != null) "Ritmo ${pattern.name} y cuenta con voz" else "Ritmo ${pattern.name}; cuenta con clic")
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo preparar el sonido", e)
            }
        }
    }

    override fun setSettings(settings: MixSettings) {
        this.settings = settings
        engine.settings = settings
    }

    override fun setLatencyOffsets(offsets: Map<String, Int>) {
        engine.offsets = offsets
    }

    override fun update(timeline: SoundTimeline, cue: Int?) {
        engine.timeline = timeline
        val silent = !settings.music && !settings.voice
        if (timeline.running && !hasFocus && !silent) requestFocus()
        val backup = fallback
        if (backup != null && cue != null && settings.voice) backup.play(cue)
    }

    override fun start() {
        if (fallback != null || engine.start()) return
        Log.w(TAG, "Sin salida de música: la cuenta suena suelta")
        fallback = CountVoice(appContext, words).also { it.prepare() }
    }

    override fun stop() {
        engine.stop()
        abandonFocus()
    }

    override fun close() {
        stop()
        engine.release()
        fallback?.close()
        executor.shutdownNow()
    }

    private fun requestFocus() {
        val result = audioManager.requestAudioFocus(focusRequest)
        hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        // Sin foco (por ejemplo, en plena llamada) no se toca: se pausa la práctica.
        if (!hasFocus) mainHandler.post { onInterrupted?.invoke() }
    }

    private fun abandonFocus() {
        if (!hasFocus) return
        audioManager.abandonAudioFocusRequest(focusRequest)
        hasFocus = false
    }

    private companion object {
        const val TAG = "DanceSound"
    }
}
