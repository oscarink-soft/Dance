package com.disisot.app.audio

import com.disisot.app.domain.practice.SoundTimeline
import com.disisot.app.domain.rhythm.Clave
import com.disisot.app.domain.rhythm.RhythmPattern
import com.disisot.app.domain.rhythm.RhythmPatterns
import com.disisot.app.domain.rhythm.RhythmSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeMixerTest {

    private val rate = 48_000

    /** 100 bpm: tiempo de 600 ms, octavo de 300 ms. Entrada de 8 tiempos desde -4800 ms. */
    private val bpm = 100
    private val countInStart = -4_800L

    private fun timeline(
        speed: Float = 1f,
        anchorReal: Long = 0,
        anchorElapsed: Long = countInStart,
        generation: Int = 1,
        end: Long? = null,
        running: Boolean = true,
        finished: Boolean = false,
    ) = SoundTimeline(
        generation = generation,
        running = running,
        anchorRealMs = anchorReal,
        anchorElapsedMs = anchorElapsed,
        speed = speed,
        musicFromMs = countInStart,
        voiceFromMs = -2_400,
        endMs = end,
        finished = finished,
    )

    /** Cada sonido es un impulso: así se ve en qué muestra exacta cae. */
    private fun impulseBank(word: SoundSample? = SoundSample(floatArrayOf(1f), 1f, 1f)) = SoundBank(
        sampleRate = rate,
        sounds = RhythmSound.entries.associateWith {
            SoundSample(floatArrayOf(1f), 1f, 1f, choke = if (it.bass) SoundSample.BASS_CHOKE else SoundSample.NO_CHOKE)
        },
        words = if (word == null) emptyList() else List(8) { word },
    )

    private fun renderer(bank: SoundBank, pattern: RhythmPattern? = RhythmPatterns.salsa(), ahead: Double = 0.0) =
        OfflineRender(PracticeMixer(bank, pattern, bpm, countsPerCycle = 8), rate, renderAheadMs = ahead)

    /** Cuadro en el que debe caer el tiempo de lección [time] si el reloj corre desde (realMs, elapsed) a [speed]. */
    private fun frameOf(time: Double, speed: Double, anchorReal: Double = 0.0, anchorElapsed: Double = countInStart.toDouble()): Long =
        ceil(((anchorReal + (time - anchorElapsed) / speed) * rate / 1_000.0) - 1e-6).toLong()

    /** Lo que debe sonar entre las casillas [from] y [until] (exclusive), con el cuadro de cada una. */
    private fun expectedHits(pattern: RhythmPattern, from: Long, until: Long, frame: (Double) -> Long): List<Pair<RhythmSound, Long>> =
        (from until until).flatMap { slot -> pattern.hitsAt(slot).map { it.sound to frame(slot * 300.0) } }

    private fun OfflineRender.allHits() =
        triggers.filter { it.kind == TriggerKind.HIT }.map { (it.tag as RhythmSound) to it.frame }

    /** Orden estable para comparar: por cuadro y luego por sonido. */
    private fun List<Pair<RhythmSound, Long>>.ordered() = sortedWith(compareBy({ it.second }, { it.first.ordinal }))

    @Test
    fun `cada golpe cae en la muestra exacta a 1x 0_75x y 0_5x con clave 2-3 y 3-2`() {
        for (clave in Clave.entries) {
            for (speed in listOf(1f, 0.75f, 0.5f)) {
                val pattern = RhythmPatterns.salsa(clave)
                val r = renderer(impulseBank(), pattern)
                // La entrada (8 tiempos) y dos vueltas: 24 tiempos.
                r.render(24 * 0.6 / speed) { timeline(speed = speed) } // hasta antes del 1 de la tercera vuelta
                val expected = expectedHits(pattern, -16, 32) { frameOf(it, speed.toDouble()) }
                assertEquals("clave $clave a ${speed}x", expected.ordered(), r.allHits().ordered())
            }
        }
    }

    @Test
    fun `el sonido de cada golpe empieza justo en esa muestra`() {
        val bank = SoundBank(rate, mapOf(RhythmSound.CLAVE to SoundSample(floatArrayOf(0.5f, 0.25f), 1f, 1f)), emptyList())
        val r = renderer(bank, RhythmPatterns.salsa(Clave.SON_2_3))
        val out = r.render(6.0, settings = { MixSettings(musicVolume = 1f) }) { timeline(speed = 0.75f) }.left()
        // Primera clave de la entrada: casilla -14 (el 2), a 0.75x.
        val frame = frameOf(-14 * 300.0, 0.75).toInt()
        assertEquals(0f, out[frame - 1], 0f)
        // La clave del patrón va a 0.95.
        assertEquals(0.5f * 0.95f, out[frame], 0.005f)
        assertEquals(0.25f * 0.95f, out[frame + 1], 0.005f)
        assertEquals(0f, out[frame + 2], 0f)
    }

    @Test
    fun `un cambio de velocidad a mitad del compas no repite ni salta golpes`() {
        val pattern = RhythmPatterns.salsa()
        val switchAt = 3_290L // elapsed -1510: entre dos casillas
        val before = timeline()
        val after = timeline(speed = 0.5f, anchorReal = switchAt, anchorElapsed = countInStart + switchAt)
        for (ahead in listOf(0.0, 40.0)) {
            val r = renderer(impulseBank(), pattern, ahead)
            r.render(12.0) { real -> if (real < switchAt) before else after }
            val hits = r.allHits()
            // Cada casilla suena una sola vez: tantos golpes como manda el patrón.
            val lastSlot = (countInStart + switchAt + (12_000 - switchAt) / 2) / 300
            val expectedCount = (-16..lastSlot).sumOf { pattern.hitsAt(it.toLong()).size }
            assertEquals("adelanto $ahead", expectedCount, hits.size)
            assertEquals(hits.size, hits.distinct().size)
            // Las que caen después de lo ya escrito siguen la nueva velocidad, exactas.
            val firstAfter = -1_200.0 // casilla -4, bien pasado el cambio
            val expected = expectedHits(pattern, -4, lastSlot + 1) {
                frameOf(it, 0.5, anchorReal = switchAt.toDouble(), anchorElapsed = (countInStart + switchAt).toDouble())
            }
            val got = hits.filter { it.second >= frameOf(firstAfter, 0.5, switchAt.toDouble(), (countInStart + switchAt).toDouble()) }
            assertEquals(expected.ordered(), got.ordered())
        }
    }

    /** Un solo sonido largo y parejo (el La del bajo, 0.5 durante 20 s) para medir la envolvente. */
    private fun sustainedBank(word: SoundSample? = null) = SoundBank(
        rate,
        mapOf(RhythmSound.BASS_A2 to SoundSample(FloatArray(rate * 20) { 0.5f }, 1f, 1f, choke = SoundSample.BASS_CHOKE)),
        if (word == null) emptyList() else List(8) { word },
    )

    private fun level(out: FloatArray, ms: Double) = out[(ms * rate / 1_000).toInt()]

    @Test
    fun `al pausar no hay golpes nuevos y la musica se apaga en 0_3 s`() {
        val r = renderer(sustainedBank())
        val pausedAt = 5_000L
        val running = timeline()
        val paused = timeline(running = false, anchorReal = pausedAt, anchorElapsed = countInStart + pausedAt)
        val out = r.render(7.0, settings = { MixSettings(musicVolume = 1f) }) { if (it < pausedAt) running else paused }.left()
        // El La suena desde el 8 de la entrada (casilla -2, -600 ms → 4.2 s reales).
        assertEquals(0.5f, level(out, 4_900.0), 0.005f)
        assertEquals(0.25f, level(out, 5_150.0), 0.01f)
        assertEquals(0f, level(out, 5_310.0), 0.001f)
        assertTrue(r.triggers.all { r.msOf(it.frame) < pausedAt })
    }

    @Test
    fun `al reanudar el ritmo empieza de nuevo en la entrada sin restos de antes`() {
        val r = renderer(impulseBank())
        val first = timeline()
        val paused = timeline(running = false, anchorReal = 2_000, anchorElapsed = countInStart + 2_000)
        val resumed = timeline(generation = 2, anchorReal = 6_000)
        r.render(8.0) { real ->
            when {
                real < 2_000 -> first
                real < 6_000 -> paused
                else -> resumed
            }
        }
        val afterResume = r.allHits().filter { r.msOf(it.second) >= 2_000 }
        val expected = expectedHits(RhythmPatterns.salsa(), -16, -9) { frameOf(it, 1.0, anchorReal = 6_000.0) }
        assertEquals(expected.ordered(), afterResume.ordered())
    }

    @Test
    fun `al terminar suena un golpe final en el 1 y nada despues`() {
        val pattern = RhythmPatterns.salsa()
        val r = renderer(impulseBank(), pattern)
        val end = 9_600L // dos vueltas
        val endReal = 14_400L
        val running = timeline(end = end)
        val finished = timeline(end = end, running = false, finished = true, anchorReal = endReal + 20, anchorElapsed = end + 20)
        r.render(16.0) { if (it < endReal + 20) running else finished }
        val endFrame = frameOf(end.toDouble(), 1.0)
        val hits = r.allHits()
        assertEquals(expectedHits(pattern, -16, 32) { frameOf(it, 1.0) }.size, hits.size)
        assertTrue(hits.all { it.second < endFrame })
        val finale = r.triggers.filter { it.kind == TriggerKind.FINALE }
        assertEquals(pattern.finale, finale.map { it.tag })
        assertTrue(finale.all { it.frame == endFrame })
        // La voz cuenta hasta el 8 de la última vuelta: el 1 final es el golpe.
        assertEquals(8, r.counts().last().first)
    }

    @Test
    fun `la voz dice 5 6 7 8 en la entrada con su punto de apoyo en el tiempo`() {
        val align = 480 // 10 ms
        val word = SoundSample(FloatArray(700).also { it[align] = 0.5f }, 1f, 1f, alignFrames = align)
        val r = renderer(impulseBank(word), pattern = null)
        val out = r.render(7.0, settings = { MixSettings(music = false) }) { timeline() }.left()
        val counts = r.counts()
        assertEquals(listOf(5, 6, 7, 8, 1, 2, 3, 4), counts.map { it.first }.take(8))
        counts.forEachIndexed { index, (_, frame) ->
            val beatFrame = frameOf((-4 + index) * 600.0, 1.0)
            assertEquals(beatFrame - align, frame)
            if (index > 0) assertEquals("tiempo $index", 0.5f, out[beatFrame.toInt()], 0.01f)
        }
    }

    @Test
    fun `la musica baja mientras habla la voz y luego vuelve`() {
        val word = SoundSample(FloatArray(rate * 150 / 1_000) { 0.2f }, 1f, 1f)
        val r = renderer(sustainedBank(word))
        val out = r.render(6.0, settings = { MixSettings(musicVolume = 1f, voiceVolume = 1f) }) { timeline() }.left()
        // El 1 cae a 4.8 s reales: la palabra dura 150 ms; el bajo (0.5) suena desde 4.2 s.
        val during = level(out, 4_900.0)
        assertEquals(0.5f * PracticeMixer.DUCK_LEVEL.toFloat() + 0.2f, during, 0.01f)
        val after = level(out, 5_350.0)
        assertTrue("vuelve: $after", after > 0.5f * 0.93f && after < 0.5f)
    }

    @Test
    fun `sin musica la voz sigue y sin voz la musica sigue`() {
        val noMusic = renderer(impulseBank())
        noMusic.render(6.0, settings = { MixSettings(music = false) }) { timeline() }
        assertTrue(noMusic.allHits().isEmpty())
        assertEquals(listOf(5, 6, 7, 8, 1, 2), noMusic.counts().map { it.first })

        val noVoice = renderer(impulseBank())
        noVoice.render(6.0, settings = { MixSettings(voice = false) }) { timeline() }
        assertTrue(noVoice.counts().isEmpty())
        assertTrue(noVoice.allHits().isNotEmpty())
    }

    @Test
    fun `un golpe un poco tarde suena enseguida y uno muy tarde se salta`() {
        val slightly = renderer(impulseBank())
        slightly.render(0.5) { timeline(anchorReal = -30) }
        assertEquals(listOf(RhythmSound.BELL_LOW to 0L, RhythmSound.CONGA_HEEL to 0L), slightly.allHits().take(2).sortedBy { it.first })

        val tooLate = renderer(impulseBank())
        tooLate.render(0.5) { timeline(anchorReal = -100) }
        assertEquals(frameOf(-4_500.0, 1.0, anchorReal = -100.0), tooLate.allHits().first().second)
    }

    @Test
    fun `con latencia de salida cada golpe se escribe antes para oirse a tiempo`() {
        // La salida va 180 ms atrasada: el cuadro f se oye en f/48 + 180 ms.
        val latency = 180.0
        val mixer = PracticeMixer(impulseBank(), RhythmPatterns.salsa(), bpm, 8)
        val hits = mutableListOf<Long>()
        mixer.onTrigger = TriggerListener { kind, _, frame -> if (kind == TriggerKind.HIT) hits += frame }
        val buffer = FloatArray(480)
        val line = timeline(anchorReal = 500)
        for (block in 0 until 200) mixer.render(buffer, 240, line, block * 5.0 + latency, MixSettings())
        // El primer golpe se oye a 500 ms reales: se escribe en el cuadro (500 - 180) ms.
        assertEquals(((500 - latency) * 48).toLong(), hits.first())
    }

    /** Palabra de prueba: una consonante de ruido y una vocal con armónicos, como una voz. */
    private fun syntheticWord(seed: Int): FloatArray {
        val random = Random(seed)
        val consonant = rate * 40 / 1_000
        val vowel = rate * 220 / 1_000
        return FloatArray(consonant + vowel) { i ->
            if (i < consonant) {
                random.nextFloat() * 0.5f - 0.25f
            } else {
                val t = (i - consonant).toDouble() / rate
                val envelope = minOf(1.0, t / 0.01) * minOf(1.0, (vowel - (i - consonant)) / (0.03 * rate))
                (envelope * (0.6 * sin(2 * PI * 180 * t) + 0.3 * sin(2 * PI * 360 * t) + 0.1 * sin(2 * PI * 540 * t))).toFloat()
            }
        }
    }

    @Test
    fun `con todo al maximo nada satura`() {
        val words = List(8) { syntheticWord(it) }
        val bank = SoundBank.build(rate, RhythmPatterns.salsa(), words)
        val r = renderer(bank)
        val out = r.render(20.0, settings = { MixSettings(musicVolume = 1f, voiceVolume = 1f) }) { timeline() }
        assertTrue(out.all { it.isFinite() })
        val peak = out.maxOf { abs(it) }
        assertTrue("pico $peak", peak <= 1f)
        assertTrue("se oye algo", peak > 0.3f)
    }

    @Test
    fun `al volumen normal ni la musica sola ni la voz llegan al limitador`() {
        val words = List(8) { syntheticWord(it) }
        val bank = SoundBank.build(rate, RhythmPatterns.salsa(), words)
        for (clave in Clave.entries) {
            val music = renderer(bank, RhythmPatterns.salsa(clave))
                .render(20.0, settings = { MixSettings(voice = false) }) { timeline() }
            val peak = music.maxOf { abs(it) }
            assertTrue("música $clave: pico $peak", peak in 0.5f..0.8f)
        }
        val voice = renderer(bank).render(10.0, settings = { MixSettings(music = false) }) { timeline() }
        assertTrue(voice.maxOf { abs(it) } <= 0.8f + 1e-4f)
    }
}
