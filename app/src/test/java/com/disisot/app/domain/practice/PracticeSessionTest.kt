package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeSessionTest {

    /** 100 bpm: un tiempo cada 600 ms; 8 tiempos = una vuelta de 4.8 s. */
    private fun session(bpm: Int = 100, loopMs: Long = 4_800) =
        PracticeSession(bpm = bpm, countsPerCycle = 8, firstCountMs = 0, loopMs = loopMs, laps = 4)

    private var now = 0L
    private val cues = mutableListOf<Int>()

    /** Avanza en pasos de 16 ms (una pantalla a 60 Hz) y junta los números dichos. */
    private fun PracticeSession.advance(durationMs: Long, inFrame: Boolean = true): SessionSnapshot {
        val end = now + durationMs
        var last = update(now, inFrame).also { it.cue?.let(cues::add) }
        while (now < end) {
            now = minOf(now + 16, end)
            last = update(now, inFrame).also { it.cue?.let(cues::add) }
        }
        return last
    }

    /** Llega a "bailando" desde cero: 1 s quieto en cuadro + entrada de 4 tiempos. */
    private fun PracticeSession.startDancing(): SessionSnapshot {
        advance(1_000)
        return advance(2_400)
    }

    @Test
    fun `espera a verte un segundo y arranca con la entrada cinco seis siete ocho`() {
        val s = session()
        assertEquals(SessionPhase.WAITING, s.advance(990).phase)
        val start = s.advance(10)
        assertEquals(SessionPhase.COUNT_IN, start.phase)
        assertEquals(5, start.count)

        val beforeOne = s.advance(2_399)
        assertEquals(SessionPhase.COUNT_IN, beforeOne.phase)
        assertEquals(8, beforeOne.count)
        val one = s.advance(1)
        assertEquals(SessionPhase.DANCING, one.phase)
        assertEquals(1, one.count)
        assertEquals(listOf(5, 6, 7, 8, 1), cues)
    }

    @Test
    fun `si sales antes del segundo vuelve a esperar el segundo completo`() {
        val s = session()
        s.advance(800)
        s.advance(100, inFrame = false)
        assertEquals(SessionPhase.WAITING, s.advance(990).phase)
        assertEquals(SessionPhase.COUNT_IN, s.advance(20).phase)
    }

    @Test
    fun `durante la entrada la silueta espera quieta en la pose inicial`() {
        val s = session()
        s.advance(1_000)
        val times = (1..10).map { s.advance(200).lessonTimeMs }
        assertTrue(times.all { it == 0L })
        assertTrue(s.advance(1_000).lessonTimeMs > 0)
    }

    @Test
    fun `la cuenta y la vuelta avanzan al ritmo de la leccion`() {
        val s = session()
        s.startDancing()
        val snap = s.advance(4_800 + 600 * 2 + 10)
        assertEquals(1, snap.lap)
        assertEquals(3, snap.count)
    }

    @Test
    fun `la voz dice cada tiempo una vez sin saltar ninguno`() {
        val s = session()
        s.startDancing()
        s.advance(4_800 * 2)
        val expected = listOf(5, 6, 7, 8) + (1..8) + (1..8) + listOf(1)
        assertEquals(expected, cues)
    }

    @Test
    fun `la voz se adelanta un poco para compensar la latencia de audio`() {
        val s = session()
        s.advance(1_000)
        assertEquals(listOf(5), cues)
        cues.clear()
        s.advance(600 - 41) // a 41 ms del 6: todavía no
        assertEquals(emptyList<Int>(), cues)
        s.advance(2) // a 39 ms: ya suena
        assertEquals(listOf(6), cues)
    }

    @Test
    fun `a media velocidad todo dura el doble`() {
        val s = session()
        s.setSpeed(0.5f, now)
        s.advance(1_000)
        assertEquals(SessionPhase.COUNT_IN, s.advance(4_799).phase)
        val one = s.advance(1)
        assertEquals(SessionPhase.DANCING, one.phase)
        assertEquals(1, one.count)
        assertEquals(0.5f, one.speed)
        assertEquals(2, s.advance(1_200).count)
    }

    @Test
    fun `cambiar la velocidad a mitad conserva la posicion`() {
        val s = session()
        s.startDancing()
        val before = s.advance(1_000).elapsedMs
        s.setSpeed(0.75f, now)
        assertEquals(before, s.update(now, true).elapsedMs)
        assertEquals(before + 750, s.advance(1_000).elapsedMs)
    }

    @Test
    fun `sin bucle termina tras cuatro vueltas`() {
        val s = session()
        s.startDancing()
        assertEquals(SessionPhase.DANCING, s.advance(4 * 4_800 - 20).phase)
        val end = s.advance(40)
        assertEquals(SessionPhase.FINISHED, end.phase)
        assertNull(end.count)
        assertEquals(3, end.lap)
        assertEquals(SessionPhase.FINISHED, s.advance(5_000).phase)
    }

    @Test
    fun `con bucle sigue despues de cuatro vueltas`() {
        val s = session()
        s.setLoop(true)
        s.startDancing()
        val snap = s.advance(6 * 4_800 + 100)
        assertEquals(SessionPhase.DANCING, snap.phase)
        assertEquals(6, snap.lap)
    }

    @Test
    fun `salir del cuadro dos segundos pausa y retoma desde el inicio del compas`() {
        val s = session()
        s.startDancing()
        s.advance(4_800 + 1_000) // segunda vuelta, tiempo 2
        assertEquals(SessionPhase.DANCING, s.advance(1_900, inFrame = false).phase)
        val paused = s.advance(200, inFrame = false)
        assertEquals(SessionPhase.WAITING, paused.phase)
        assertTrue(paused.interrupted)
        assertEquals(4_800L, paused.elapsedMs)
        assertNull(paused.count)

        cues.clear()
        s.advance(1_000)
        val countIn = s.update(now, true)
        assertEquals(SessionPhase.COUNT_IN, countIn.phase)
        assertFalse("al volver a contar ya no está interrumpida", countIn.interrupted)
        val one = s.advance(2_400)
        assertEquals(SessionPhase.DANCING, one.phase)
        assertEquals(1, one.count)
        assertEquals(1, one.lap)
        assertEquals(listOf(5, 6, 7, 8, 1), cues)
    }

    @Test
    fun `pasar a segundo plano interrumpe al instante y retoma desde el compas`() {
        val s = session()
        s.startDancing()
        s.advance(4_800 + 1_500) // vuelta 2, tiempo 3
        s.interrupt(now)
        val waiting = s.update(now, inFrame = true)
        assertEquals(SessionPhase.WAITING, waiting.phase)
        assertTrue(waiting.interrupted)
        assertEquals(4_800L, waiting.elapsedMs)

        // Interrumpir cuando no corre no cambia nada.
        s.togglePause(now)
        s.interrupt(now)
        assertEquals(SessionPhase.PAUSED, s.update(now, inFrame = true).phase)
    }

    @Test
    fun `tiempo de leccion de un cuadro de camara solo mientras se baila`() {
        val s = session()
        s.advance(1_200)
        assertNull("en la entrada no se compara", s.danceTimeAt(now))
        val one = s.advance(2_400) // la entrada empezó en 1 008 ms: ya pasó el 1
        assertEquals(SessionPhase.DANCING, one.phase)
        val elapsed = one.elapsedMs
        // Un cuadro tomado 100 ms antes corresponde a 100 ms antes en la lección.
        assertEquals(elapsed - 100, s.danceTimeAt(now - 100))
        // Uno tomado antes del 1 (aún en la entrada) no cuenta.
        assertNull(s.danceTimeAt(now - elapsed - 50))
    }

    @Test
    fun `una salida breve no pausa`() {
        val s = session()
        s.startDancing()
        s.advance(1_500, inFrame = false)
        assertEquals(SessionPhase.DANCING, s.advance(100).phase)
    }

    @Test
    fun `la pausa manual no se reanuda sola`() {
        val s = session()
        s.startDancing()
        s.advance(1_000)
        s.togglePause(now)
        assertEquals(SessionPhase.PAUSED, s.advance(5_000).phase)

        s.togglePause(now)
        assertEquals(SessionPhase.WAITING, s.update(now, true).phase)
        assertFalse(s.update(now, true).interrupted)
        s.advance(1_000)
        assertEquals(SessionPhase.COUNT_IN, s.update(now, true).phase)
    }

    @Test
    fun `pausar mientras espera evita que arranque solo`() {
        val s = session()
        s.togglePause(now)
        assertEquals(SessionPhase.PAUSED, s.advance(3_000).phase)
    }

    @Test
    fun `reiniciar vuelve a la primera vuelta`() {
        val s = session()
        s.startDancing()
        s.advance(4 * 4_800)
        assertEquals(SessionPhase.FINISHED, s.update(now, true).phase)
        s.restart()
        val waiting = s.update(now, true)
        assertEquals(SessionPhase.WAITING, waiting.phase)
        assertEquals(0L, waiting.elapsedMs)
        s.advance(1_000)
        assertEquals(5, s.update(now, true).count)
    }

    @Test
    fun `con un tempo de milisegundos no enteros la entrada empieza en cinco`() {
        val s = session(bpm = 110, loopMs = 4_364)
        s.advance(1_000)
        val start = s.update(now, true)
        assertEquals(SessionPhase.COUNT_IN, start.phase)
        assertEquals(5, start.count)
        s.advance(60_000)
        // Cada tiempo una vez: 5..8 y después 1..8 seguidos, sin repetir.
        val dance = cues.drop(4)
        assertEquals(listOf(5, 6, 7, 8), cues.take(4))
        dance.forEachIndexed { i, c -> assertEquals(i % 8 + 1, c) }
    }

    @Test
    fun `con musica la entrada dura 8 tiempos y la voz solo dice 5 6 7 8`() {
        val s = session()
        s.setCountInBeats(PracticeSession.MUSIC_COUNT_IN_BEATS)
        s.advance(1_000)
        val start = s.update(now, true)
        assertEquals(SessionPhase.COUNT_IN, start.phase)
        assertEquals(1, start.count)
        assertEquals(-4_800L, start.elapsedMs)
        assertEquals(SessionPhase.COUNT_IN, s.advance(4_799).phase)
        assertEquals(SessionPhase.DANCING, s.advance(1).phase)
        assertEquals(listOf(5, 6, 7, 8, 1), cues)

        val line = s.soundTimeline()
        assertEquals(-4_800L, line.musicFromMs)
        assertEquals(-2_400L, line.voiceFromMs)
        assertEquals(4 * 4_800L, line.endMs)
        assertTrue(line.running)
    }

    @Test
    fun `la linea de tiempo del audio sigue al reloj de la sesion`() {
        val s = session()
        assertEquals(false, s.soundTimeline().running)
        s.advance(1_000)
        val line = s.soundTimeline()
        assertEquals(1, line.generation)
        assertEquals(now, line.anchorRealMs)
        assertEquals(-2_400L, line.anchorElapsedMs)
        assertEquals(-2_400L, line.musicFromMs)
        assertEquals(-2_400L, line.voiceFromMs)
        // El audio calcula el mismo tiempo de lección que la pantalla.
        val later = s.advance(3_000)
        assertEquals(later.elapsedMs.toDouble(), s.soundTimeline().elapsedAt(now.toDouble()), 1.0)

        s.setSpeed(0.5f, now)
        val slow = s.advance(1_000)
        assertEquals(slow.elapsedMs.toDouble(), s.soundTimeline().elapsedAt(now.toDouble()), 1.0)
        assertEquals(1, s.soundTimeline().generation) // cambiar la velocidad no es un salto

        s.togglePause(now)
        assertEquals(false, s.soundTimeline().running)
        s.togglePause(now)
        s.advance(1_100)
        assertEquals(2, s.soundTimeline().generation) // reanudar empieza otra entrada
        assertEquals(0L, s.soundTimeline().musicFromMs + 2_400) // desde el compás de la pausa

        s.setLoop(true)
        assertNull(s.soundTimeline().endMs)
    }

    @Test
    fun `con adelanto de audio el reloj arranca un poco despues y la cuenta espera`() {
        val s = session()
        s.setAudioLead(150)
        s.advance(1_000)
        val startedAt = now
        assertEquals(startedAt + 150, s.soundTimeline().anchorRealMs)
        assertEquals(-2_400L, s.advance(150).elapsedMs)
        assertEquals(-2_300L, s.advance(100).elapsedMs)
        // Al terminar, la vuelta dura lo mismo: solo se corrió el arranque.
        assertEquals(SessionPhase.COUNT_IN, s.advance(2_299).phase)
        assertEquals(SessionPhase.DANCING, s.advance(1).phase)
    }

    @Test
    fun `una llamada pausa y no se reanuda sola`() {
        val s = session()
        s.startDancing()
        s.advance(4_800 + 1_000)
        s.pause(now)
        assertEquals(SessionPhase.PAUSED, s.advance(5_000).phase)
        assertEquals(4_800L, s.update(now, true).resumeElapsedMs)
        s.togglePause(now)
        assertEquals(SessionPhase.WAITING, s.update(now, true).phase)

        val waiting = session()
        waiting.pause(now)
        assertEquals(SessionPhase.PAUSED, waiting.advance(3_000).phase)
    }

    @Test
    fun `el estado bailable acepta listo y acercate`() {
        assertTrue(FramingStatus.OK.allowsDancing())
        assertTrue(FramingStatus.MOVE_CLOSER.allowsDancing())
        assertFalse(FramingStatus.MOVE_BACK.allowsDancing())
        assertFalse(FramingStatus.NO_PERSON.allowsDancing())
    }
}
