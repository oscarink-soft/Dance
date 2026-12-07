package com.disisot.app.audio

import com.disisot.app.domain.practice.PracticeSession
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.rhythm.Clave
import com.disisot.app.domain.rhythm.RhythmPatterns
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Muestras de audio para escuchar el ritmo fuera de la app, hechas con el mismo código: la sesión
 * (entrada de 8 tiempos, vueltas, final) y el mezclador, como lo hará el hilo de audio.
 *
 * Solo corre si se pide: DANCE_SAMPLES_OUT=carpeta de salida y, para la voz,
 * DANCE_SAMPLES_VOICE=carpeta con 1.wav … 8.wav (las palabras de la cuenta).
 */
class RhythmSamplesRender {
    private val rate = 48_000

    @Test
    fun render() {
        val out = System.getenv("DANCE_SAMPLES_OUT")
        assumeTrue("DANCE_SAMPLES_OUT no está definido", out != null)
        val folder = File(out!!).apply { mkdirs() }
        val words = System.getenv("DANCE_SAMPLES_VOICE")?.let { dir ->
            (1..8).map { Samples.voiceWord(File(dir, "$it.wav").readBytes(), rate)!! }
        }
        for (speed in listOf(1f, 0.75f, 0.5f)) {
            write(File(folder, "ritmo-salsa-${label(speed)}x.wav"), speed, Clave.SON_2_3, words = null)
        }
        if (words != null) write(File(folder, "ritmo-salsa-1x-con-voz.wav"), 1f, Clave.SON_2_3, words)
        write(File(folder, "ritmo-salsa-clave-3-2-1x.wav"), 1f, Clave.SON_3_2, words = null)
    }

    private fun label(speed: Float) = if (speed == 1f) "1" else speed.toString().replace(".", "_")

    /** Una práctica de 2 vueltas a 100 bpm, desde que te ve hasta que se apaga el golpe final. */
    private fun write(file: File, speed: Float, clave: Clave, words: List<FloatArray>?) {
        val pattern = RhythmPatterns.salsa(clave)
        val bank = SoundBank.build(rate, pattern, words)
        val mixer = PracticeMixer(bank, pattern, bpm = 100, countsPerCycle = 8)
        val session = PracticeSession(bpm = 100, countsPerCycle = 8, firstCountMs = 0, loopMs = 4_800, laps = 2)
        session.setCountInBeats(PracticeSession.MUSIC_COUNT_IN_BEATS)
        session.setSpeed(speed, 0)
        val settings = MixSettings(voice = words != null)
        val block = 240
        val buffer = FloatArray(block * 2)
        val samples = ArrayList<Short>()
        val startMs = 700.0 // 0.3 s de silencio antes de la entrada (arranca al verte 1 s)
        var frame = 0L
        var finishedAt = -1.0
        while (true) {
            val realMs = startMs + frame * 1_000.0 / rate
            val snapshot = session.update(realMs.toLong(), inFrame = true)
            if (snapshot.phase == SessionPhase.FINISHED && finishedAt < 0) finishedAt = realMs
            if (finishedAt >= 0 && realMs > finishedAt + 2_000) break
            mixer.render(buffer, block, session.soundTimeline(), realMs, settings)
            for (value in buffer) samples += (value * 32_767).toInt().coerceIn(-32_768, 32_767).toShort()
            frame += block
        }
        file.writeBytes(Wav.pcm16(samples.toShortArray(), rate, channels = 2))
        println("Muestra: ${file.path} (${"%.1f".format(frame.toDouble() / rate)} s)")
    }
}
