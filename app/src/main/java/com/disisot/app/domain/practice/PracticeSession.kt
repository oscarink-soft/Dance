package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Lesson

enum class SessionPhase {
    /** Esperando a que la persona entre completa al cuadro. Arranca sola al verla 1 s. */
    WAITING,

    /**
     * Entrada antes del 1, al tempo de la lección: "5, 6, 7, 8". Con música son 8 tiempos: 4 de
     * ritmo solo y luego la voz cuenta "5, 6, 7, 8" encima.
     */
    COUNT_IN,

    DANCING,

    /** Pausa pedida con el botón: no se reanuda sola. */
    PAUSED,

    /** Sin bucle, tras completar las vueltas. */
    FINISHED,
}

/** Lo que la interfaz necesita en cada cuadro. */
data class SessionSnapshot(
    val phase: SessionPhase,
    /** Milisegundos de lección desde el primer 1; negativo durante la entrada. */
    val elapsedMs: Long,
    /** Tiempo del video/poses que corresponde mostrar (quieto durante la entrada). */
    val lessonTimeMs: Long,
    /** Tiempo de la cuenta (1..N) que suena ahora; null si no corre el reloj. */
    val count: Int?,
    /** Vuelta en curso, desde 0. */
    val lap: Int,
    /** true si se espera porque la persona salió del cuadro a mitad de la práctica (hasta la nueva entrada). */
    val interrupted: Boolean,
    val speed: Float,
    val loop: Boolean,
    /** Número a decir en esta actualización (cruzó un tiempo), o null. */
    val cue: Int? = null,
    /** Dónde empieza o retoma el baile (ms de lección desde el primer 1): siempre al inicio de un compás. */
    val resumeElapsedMs: Long = 0L,
)

/**
 * Máquina de estados de una práctica: inicio automático al verte, entrada 5-6-7-8, baile en
 * vueltas, pausa automática si sales del cuadro y fin tras [laps] vueltas sin bucle.
 *
 * Todo el tiempo se maneja en milisegundos de lección (a 1x). Los tiempos de la cuenta se
 * calculan con enteros a partir del bpm, igual que [com.disisot.app.domain.model.countAt], para
 * que el número en pantalla y la voz nunca discrepen.
 */
class PracticeSession(
    private val bpm: Int,
    private val countsPerCycle: Int,
    private val firstCountMs: Long,
    private val loopMs: Long,
    private val laps: Int = DEFAULT_LAPS,
    countInBeats: Int = SPOKEN_COUNT_IN_BEATS,
    private val startHoldMs: Long = 1_000L,
    private val leaveGraceMs: Long = 2_000L,
    /** Adelanto de la voz, en ms reales, para compensar la latencia de audio. */
    private val cueLeadMs: Long = 40L,
) {
    private val clock = LessonClock()

    var phase: SessionPhase = SessionPhase.WAITING
        private set
    var loop: Boolean = false
        private set

    /** Tiempos de la entrada: 4 sin música, 8 con música. Rige desde la próxima entrada. */
    var countInBeats: Int = countInBeats
        private set

    /**
     * Cuánto después de "ahora" arranca el reloj al empezar una entrada: el tiempo que tarda en
     * oírse lo que el audio escribe en este momento. Así el primer golpe de la entrada no se pierde.
     */
    var audioLeadMs: Long = 0L
        private set

    /** Tiempo (ms de lección desde el primer 1) donde retoma: siempre al inicio de un compás. */
    private var resumeElapsedMs = 0L
    private var countInStartMs = 0L
    private var voiceFromBeat = 0L
    private var generation = 0
    private var interrupted = false
    private var inFrameSinceMs = -1L
    private var outOfFrameSinceMs = -1L
    private var lastCueBeat = Long.MIN_VALUE

    fun setLoop(enabled: Boolean) {
        loop = enabled
    }

    fun setSpeed(speed: Float, nowMs: Long) = clock.setSpeed(speed, nowMs)

    fun setCountInBeats(beats: Int) {
        require(beats >= 1) { "La entrada necesita al menos un tiempo" }
        countInBeats = beats
    }

    fun setAudioLead(ms: Long) {
        audioLeadMs = ms.coerceIn(0L, MAX_AUDIO_LEAD_MS)
    }

    /**
     * Pausa por algo externo (una llamada, otra app que toma el audio): como el botón de pausa,
     * pero nunca reanuda. Se retoma con el botón, desde el inicio del compás.
     */
    fun pause(nowMs: Long) {
        when (phase) {
            SessionPhase.COUNT_IN, SessionPhase.DANCING -> {
                rememberBarStart(nowMs)
                clock.pause(nowMs)
                phase = SessionPhase.PAUSED
            }
            SessionPhase.WAITING -> phase = SessionPhase.PAUSED
            SessionPhase.PAUSED, SessionPhase.FINISHED -> Unit
        }
    }

    /** El reloj de la sesión para el audio: qué tiempo de la lección suena en cada instante. */
    fun soundTimeline(): SoundTimeline {
        val running = clock.isRunning && (phase == SessionPhase.COUNT_IN || phase == SessionPhase.DANCING)
        return SoundTimeline(
            generation = generation,
            running = running,
            anchorRealMs = clock.anchorRealMs,
            anchorElapsedMs = clock.anchorPositionMs,
            speed = clock.speed,
            musicFromMs = countInStartMs,
            voiceFromMs = beatStartMs(voiceFromBeat),
            endMs = if (loop) null else laps * loopMs,
            finished = phase == SessionPhase.FINISHED,
        )
    }

    /** Botón de pausa: pausa, o vuelve a esperar al usuario (que arranca con la entrada). */
    fun togglePause(nowMs: Long) {
        when (phase) {
            SessionPhase.COUNT_IN, SessionPhase.DANCING -> {
                rememberBarStart(nowMs)
                clock.pause(nowMs)
                phase = SessionPhase.PAUSED
            }
            SessionPhase.WAITING -> phase = SessionPhase.PAUSED
            SessionPhase.PAUSED -> {
                interrupted = false
                waitForUser()
            }
            SessionPhase.FINISHED -> Unit
        }
    }

    /**
     * Interrupción externa (la app pasó a segundo plano): se detiene como al salir del cuadro, sin
     * esperar la gracia, y vuelve a arrancar sola con la entrada al verte de nuevo.
     */
    fun interrupt(nowMs: Long) {
        if (phase != SessionPhase.COUNT_IN && phase != SessionPhase.DANCING) return
        rememberBarStart(nowMs)
        clock.pause(nowMs)
        interrupted = true
        waitForUser()
    }

    /**
     * Tiempo de la lección (dentro del ciclo) que sonaba en [timeMs], si en ese momento ya se
     * estaba bailando (no en la entrada); null en otro caso. Sirve para comparar un cuadro de
     * cámara con el instructor en el instante en que se tomó, no cuando terminó de procesarse.
     */
    fun danceTimeAt(timeMs: Long): Long? {
        if (phase != SessionPhase.DANCING) return null
        val elapsed = clock.position(timeMs)
        if (elapsed < resumeElapsedMs) return null
        return Math.floorMod(firstCountMs + elapsed, loopMs)
    }

    /** Empieza de nuevo desde la primera vuelta. */
    fun restart() {
        resumeElapsedMs = 0L
        interrupted = false
        waitForUser()
    }

    /**
     * Avanza la sesión. [inFrame]: si el cuerpo se ve completo. Llamar en cada cuadro de pantalla.
     */
    fun update(nowMs: Long, inFrame: Boolean): SessionSnapshot {
        trackFraming(nowMs, inFrame)
        when (phase) {
            SessionPhase.WAITING -> if (inFrameSinceMs >= 0 && nowMs - inFrameSinceMs >= startHoldMs) startCountIn(nowMs)
            SessionPhase.COUNT_IN, SessionPhase.DANCING -> {
                if (outOfFrameSinceMs >= 0 && nowMs - outOfFrameSinceMs >= leaveGraceMs) {
                    interrupt(nowMs)
                } else {
                    val elapsed = clock.position(nowMs)
                    if (phase == SessionPhase.COUNT_IN && elapsed >= resumeElapsedMs) phase = SessionPhase.DANCING
                    if (!loop && elapsed >= laps * loopMs) {
                        clock.pause(nowMs)
                        phase = SessionPhase.FINISHED
                    }
                }
            }
            SessionPhase.PAUSED, SessionPhase.FINISHED -> Unit
        }
        return snapshot(nowMs)
    }

    private fun snapshot(nowMs: Long): SessionSnapshot {
        val running = phase == SessionPhase.COUNT_IN || phase == SessionPhase.DANCING
        val elapsed = when (phase) {
            SessionPhase.WAITING, SessionPhase.PAUSED -> resumeElapsedMs
            else -> clock.position(nowMs)
        }
        val cue = if (running) nextCue(elapsed) else null
        // Durante la entrada la silueta espera quieta en la pose donde se retoma.
        val poseElapsed = if (phase == SessionPhase.COUNT_IN) resumeElapsedMs else elapsed
        return SessionSnapshot(
            phase = phase,
            elapsedMs = elapsed,
            lessonTimeMs = Math.floorMod(firstCountMs + maxOf(poseElapsed, 0L), loopMs),
            count = if (running) countAt(elapsed) else null,
            lap = Math.floorDiv(maxOf(elapsed, 0L), loopMs).toInt().coerceAtMost(if (loop) Int.MAX_VALUE else laps - 1),
            interrupted = interrupted,
            speed = clock.speed,
            loop = loop,
            cue = cue,
            resumeElapsedMs = resumeElapsedMs,
        )
    }

    /** Devuelve el tiempo a decir si, con el adelanto de audio, se cruzó uno nuevo. */
    private fun nextCue(elapsed: Long): Int? {
        val leadLessonMs = (cueLeadMs * clock.speed).toLong()
        val beat = beatIndex(elapsed + leadLessonMs)
        if (beat <= lastCueBeat) return null
        lastCueBeat = beat
        // Con la entrada larga, los primeros tiempos son solo ritmo: la voz dice "5, 6, 7, 8".
        if (beat < voiceFromBeat) return null
        return Math.floorMod(beat, countsPerCycle.toLong()).toInt() + 1
    }

    private fun startCountIn(nowMs: Long) {
        val resumeBeat = beatIndex(resumeElapsedMs)
        val firstBeat = resumeBeat - countInBeats
        val start = beatStartMs(firstBeat)
        // El tiempo -1 hace que el primer número de la entrada suene justo al empezar.
        lastCueBeat = firstBeat - 1
        voiceFromBeat = resumeBeat - minOf(countInBeats, SPOKEN_COUNT_IN_BEATS)
        countInStartMs = start
        interrupted = false
        generation++
        clock.start(nowMs + audioLeadMs, start)
        phase = SessionPhase.COUNT_IN
    }

    private fun waitForUser() {
        phase = SessionPhase.WAITING
        inFrameSinceMs = -1L
    }

    /** Al pausar, se retoma desde el inicio del compás en curso (los bailarines vuelven al 1). */
    private fun rememberBarStart(nowMs: Long) {
        val elapsed = clock.position(nowMs)
        if (elapsed < resumeElapsedMs) return // aún en la entrada: se conserva el punto de inicio
        val bar = Math.floorDiv(beatIndex(elapsed), countsPerCycle.toLong())
        resumeElapsedMs = beatStartMs(bar * countsPerCycle)
    }

    private fun trackFraming(nowMs: Long, inFrame: Boolean) {
        if (inFrame) {
            if (inFrameSinceMs < 0) inFrameSinceMs = nowMs
            outOfFrameSinceMs = -1L
        } else {
            if (outOfFrameSinceMs < 0) outOfFrameSinceMs = nowMs
            inFrameSinceMs = -1L
        }
    }

    private fun countAt(elapsed: Long): Int = Math.floorMod(beatIndex(elapsed), countsPerCycle.toLong()).toInt() + 1

    private fun beatIndex(elapsed: Long): Long = Math.floorDiv(elapsed * bpm, 60_000L)

    /** Primer milisegundo (entero) que pertenece al tiempo [beat]. */
    private fun beatStartMs(beat: Long): Long = -Math.floorDiv(-beat * 60_000L, bpm.toLong())

    companion object {
        const val DEFAULT_LAPS = 4

        /** La entrada hablada: "5, 6, 7, 8". */
        const val SPOKEN_COUNT_IN_BEATS = 4

        /** Con música, la entrada dura una vuelta: 4 tiempos de ritmo y luego "5, 6, 7, 8". */
        const val MUSIC_COUNT_IN_BEATS = 8

        /** Ni una bocina Bluetooth lenta tarda más que esto. */
        const val MAX_AUDIO_LEAD_MS = 600L

        fun forLesson(lesson: Lesson): PracticeSession = PracticeSession(
            bpm = lesson.summary.bpm,
            countsPerCycle = lesson.summary.countsPerCycle,
            firstCountMs = lesson.firstCountMs,
            loopMs = lesson.loopDurationMs,
        )
    }
}

/** El cuerpo se ve lo bastante bien para bailar (también si está algo lejos). */
fun FramingStatus.allowsDancing(): Boolean = this == FramingStatus.OK || this == FramingStatus.MOVE_CLOSER
