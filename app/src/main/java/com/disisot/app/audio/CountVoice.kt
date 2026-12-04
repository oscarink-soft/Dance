package com.disisot.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.disisot.app.R
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Sonido de la cuenta. La interfaz permite probar el ViewModel sin audio. */
interface CountSound : AutoCloseable {
    /** Prepara los sonidos en segundo plano. Mientras tanto [play] puede no sonar. */
    fun prepare()

    /** Marca el tiempo [count] (1..8). Llamar justo en el tiempo: no se retrasa ni se encola. */
    fun play(count: Int)

    override fun close()
}

/**
 * La cuenta "uno … ocho" con la voz del teléfono.
 *
 * Decir cada número con TextToSpeech en vivo llegaría tarde (la síntesis tarda 100–400 ms y
 * varía). Por eso la primera vez se sintetiza cada número a un archivo, se le recorta el
 * silencio inicial y se carga en [SoundPool], que lo reproduce al instante. Los archivos quedan
 * en la caché para las siguientes prácticas.
 *
 * Si el teléfono no tiene voz en español (o falla), se usa un clic con acento en 1 y 5. El clic
 * también suena mientras la voz se prepara la primera vez.
 */
class CountVoice(context: Context) : CountSound {
    private val appContext = context.applicationContext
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
    @Volatile private var words: IntArray? = null
    @Volatile private var closed = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status -> if (status == 0) loaded += sampleId }
    }

    override fun prepare() {
        executor.execute {
            try {
                clicks = loadClicks()
                words = loadVoice()
                Log.i(TAG, if (words != null) "Cuenta con voz" else "Cuenta con clic: no hay voz en español")
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo preparar la voz; se usa el clic", e)
            }
        }
    }

    override fun play(count: Int) {
        if (closed) return
        val voice = words
        val id = if (voice != null && voice.all { it in loaded }) {
            voice[Math.floorMod(count - 1, voice.size)]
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

    private fun cacheDir() = File(appContext.cacheDir, CACHE_DIR).apply { mkdirs() }

    private fun load(file: File): Int = synchronized(lock) {
        check(!closed) { "cerrado" }
        soundPool.load(file.path, 1)
    }

    private fun loadClicks(): IntArray = listOf(false, true).map { accent ->
        val file = File(cacheDir(), if (accent) "click-accent.wav" else "click.wav")
        if (!file.exists()) file.writeBytes(Click.wav(accent))
        load(file)
    }.toIntArray()

    /** Carga los números ya sintetizados, o los sintetiza; null si no hay voz disponible. */
    private fun loadVoice(): IntArray? {
        val texts = appContext.resources.getStringArray(R.array.count_words)
        // El nombre depende del texto: si cambian las palabras, se vuelven a generar.
        val key = Integer.toHexString(texts.joinToString("|").hashCode())
        val files = texts.indices.map { File(cacheDir(), "voice-$key-${it + 1}.wav") }
        if (files.any { it.length() <= MIN_WAV_BYTES } && !synthesize(texts, files)) return null
        return files.map(::load).toIntArray()
    }

    private fun synthesize(texts: Array<String>, files: List<File>): Boolean {
        val initStatus = AtomicInteger(TextToSpeech.ERROR)
        val initialized = CountDownLatch(1)
        val tts = TextToSpeech(appContext) { status ->
            initStatus.set(status)
            initialized.countDown()
        }
        try {
            if (!initialized.await(INIT_TIMEOUT_S, TimeUnit.SECONDS) || initStatus.get() != TextToSpeech.SUCCESS) return false
            val locale = spanishLocale(tts) ?: return false
            tts.language = locale
            tts.setSpeechRate(SPEECH_RATE)

            val done = CountDownLatch(texts.size)
            val failed = AtomicBoolean(false)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = done.countDown()

                @Deprecated("Requerido por la clase base")
                override fun onError(utteranceId: String?) {
                    failed.set(true)
                    done.countDown()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    failed.set(true)
                    done.countDown()
                }
            })
            val raw = files.map { File(it.parentFile, "${it.nameWithoutExtension}.tmp.wav") }
            texts.forEachIndexed { i, text ->
                if (tts.synthesizeToFile(text, Bundle(), raw[i], "count-${i + 1}") != TextToSpeech.SUCCESS) return false
            }
            if (!done.await(SYNTH_TIMEOUT_S, TimeUnit.SECONDS) || failed.get()) return false
            raw.forEachIndexed { i, file ->
                files[i].writeBytes(Wav.trimLeadingSilence(file.readBytes()))
                file.delete()
            }
            return true
        } finally {
            tts.shutdown()
        }
    }

    /** El español del teléfono si lo tiene (p. ej. es-MX), si no el de la app, si no cualquier español. */
    private fun spanishLocale(tts: TextToSpeech): Locale? {
        val preferred = Locale.forLanguageTag(appContext.getString(R.string.count_voice_locale))
        val candidates = listOfNotNull(
            Locale.getDefault().takeIf { it.language == preferred.language },
            preferred,
            Locale.forLanguageTag(preferred.language),
        )
        return candidates.firstOrNull { tts.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
    }

    private companion object {
        const val TAG = "DanceVoice"
        const val CACHE_DIR = "count"
        const val MAX_STREAMS = 3
        const val MIN_WAV_BYTES = 44L

        /** Un poco más rápido que lo normal: "cuatro" debe caber en un tiempo a 1x (~600 ms). */
        const val SPEECH_RATE = 1.25f
        const val INIT_TIMEOUT_S = 8L
        const val SYNTH_TIMEOUT_S = 15L
    }
}
