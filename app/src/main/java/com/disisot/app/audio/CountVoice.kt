package com.disisot.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Sonido de la cuenta por separado, con [SoundPool]. */
interface CountSound : AutoCloseable {
    /** Prepara los sonidos en segundo plano. Mientras tanto [play] puede no sonar. */
    fun prepare()

    /** Marca el tiempo [count] (1..8). Llamar justo en el tiempo: no se retrasa ni se encola. */
    fun play(count: Int)

    override fun close()
}

/**
 * Respaldo de la cuenta si no se puede abrir la salida de audio de la música
 * ([AudioEngine]): cada número se reproduce suelto con [SoundPool] cuando la sesión cruza un
 * tiempo. Sin música.
 *
 * Si el teléfono no tiene voz en español (o falla), se usa un clic con acento en 1 y 5. El clic
 * también suena mientras la voz se prepara la primera vez.
 */
class CountVoice(context: Context, private val words: VoiceWords = VoiceWords(context)) : CountSound {
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "dance-voice") }
    private val lock = Any()
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .build()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()

    @Volatile private var clicks: IntArray? = null
    @Volatile private var voice: IntArray? = null
    @Volatile private var closed = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status -> if (status == 0) loaded += sampleId }
    }

    override fun prepare() {
        executor.execute {
            try {
                clicks = loadClicks()
                voice = words.files()?.map(::load)?.toIntArray()
                Log.i(TAG, if (voice != null) "Cuenta con voz (respaldo)" else "Cuenta con clic: no hay voz en español")
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo preparar la voz; se usa el clic", e)
            }
        }
    }

    override fun play(count: Int) {
        if (closed) return
        val spoken = voice
        val id = if (spoken != null && spoken.all { it in loaded }) {
            spoken[Math.floorMod(count - 1, spoken.size)]
        } else {
            val click = clicks ?: return
            if (count == 1 || count == 5) click[1] else click[0]
        }
        if (id in loaded) soundPool.play(id, 1f, 1f, 1, 0, 1f)
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            executor.shutdownNow()
            soundPool.release()
        }
    }

    private fun load(file: File): Int = synchronized(lock) {
        check(!closed) { "cerrado" }
        soundPool.load(file.path, 1)
    }

    private fun loadClicks(): IntArray = listOf(false, true).map { accent ->
        val file = File(words.cacheDir(), if (accent) "click-accent.wav" else "click.wav")
        if (!file.exists()) file.writeBytes(Click.wav(accent))
        load(file)
    }.toIntArray()

    private companion object {
        const val TAG = "DanceVoice"
        const val MAX_STREAMS = 3
    }
}
