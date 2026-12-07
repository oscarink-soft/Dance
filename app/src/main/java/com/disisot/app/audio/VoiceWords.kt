package com.disisot.app.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.disisot.app.R
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Las palabras de la cuenta ("uno" … "ocho") con la voz del teléfono, como archivos WAV.
 *
 * Decir cada número con TextToSpeech en vivo llegaría tarde (la síntesis tarda 100–400 ms y
 * varía). Por eso la primera vez se sintetiza cada número a un archivo, se le recorta el silencio
 * inicial y se guarda en la caché para las siguientes prácticas.
 */
class VoiceWords(context: Context) {
    private val appContext = context.applicationContext

    /**
     * Los archivos de "uno" … "ocho", sintetizándolos si hace falta. Bloquea (puede tardar unos
     * segundos la primera vez): llamar en segundo plano. null si el teléfono no tiene voz en español.
     */
    fun files(): List<File>? {
        val texts = appContext.resources.getStringArray(R.array.count_words)
        // El nombre depende del texto: si cambian las palabras, se vuelven a generar.
        val key = Integer.toHexString(texts.joinToString("|").hashCode())
        val folder = File(appContext.cacheDir, CACHE_DIR).apply { mkdirs() }
        val files = texts.indices.map { File(folder, "voice-$key-${it + 1}.wav") }
        if (files.any { it.length() <= MIN_WAV_BYTES } && !synthesize(texts, files)) return null
        return files
    }

    /** Carpeta de la caché (también guarda los clics del respaldo). */
    fun cacheDir(): File = File(appContext.cacheDir, CACHE_DIR).apply { mkdirs() }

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
        const val CACHE_DIR = "count"
        const val MIN_WAV_BYTES = 44L

        /** Un poco más rápido que lo normal: "cuatro" debe caber en un tiempo a 1x (~600 ms). */
        const val SPEECH_RATE = 1.25f
        const val INIT_TIMEOUT_S = 8L
        const val SYNTH_TIMEOUT_S = 15L
    }
}
