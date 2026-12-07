package com.disisot.app.domain.rhythm

/** Sentido de la clave de son: 2-3 (dos golpes en el primer compás) o 3-2. */
enum class Clave(val label: String) {
    SON_2_3("2-3"),
    SON_3_2("3-2"),
    ;

    companion object {
        val DEFAULT = SON_2_3

        /** "2-3" o "3-2"; null si no es ninguno. */
        fun parse(text: String): Clave? = entries.firstOrNull { it.label == text.trim() }
    }
}

/** Ritmo de la lección tal como lo pide lesson.json: qué patrón y en qué sentido va la clave. */
data class LessonRhythm(val pattern: String, val clave: Clave = Clave.DEFAULT) {
    companion object {
        const val SALSA = "salsa"

        /** Patrón por defecto: la salsa con su ritmo; cualquier otro estilo, una campana en cada tiempo. */
        fun defaultFor(style: String): LessonRhythm = LessonRhythm(if (style == SALSA) SALSA else RhythmPatterns.BEAT_NAME)

        /** Patrones que la app sabe tocar (lo que se valida al leer la lección). */
        val KNOWN_PATTERNS = setOf(SALSA, RhythmPatterns.BEAT_NAME)
    }
}

/**
 * Sonidos de los instrumentos. Las notas del bajo van como sonidos aparte: cada una se prepara una
 * vez al abrir la práctica.
 */
enum class RhythmSound(val bass: Boolean = false) {
    CLAVE,

    /** Campana (cencerro de bongó) en la boca: grave y abierta. */
    BELL_LOW,

    /** Campana en el cuello: más aguda y seca. */
    BELL_HIGH,

    /** Conga: golpe de palma con el talón, apagado. */
    CONGA_HEEL,

    /** Conga: punta de los dedos, suave. */
    CONGA_TIP,

    /** Conga: golpe seco (slap). */
    CONGA_SLAP,

    /** Conga: tono abierto. */
    CONGA_OPEN,

    /** Tumbadora (el tambor grave): tono abierto. */
    TUMBA_OPEN,

    BASS_A2(bass = true),
    BASS_B2(bass = true),
    BASS_E2(bass = true),
    BASS_E3(bass = true),
}

/** Un golpe del patrón: en qué octavo de la vuelta cae, qué suena y con qué fuerza (0..1). */
data class RhythmHit(val slot: Int, val sound: RhythmSound, val gain: Float = 1f)

/**
 * Un patrón que se repite cada [beats] tiempos, en una cuadrícula de [slotsPerBeat] golpes por
 * tiempo (2 = octavos). La casilla 0 es el 1 de la cuenta.
 *
 * [finale]: lo que suena en el último 1, al terminar la práctica (todo junto, una sola vez).
 */
class RhythmPattern(
    val name: String,
    val beats: Int,
    val slotsPerBeat: Int,
    val hits: List<RhythmHit>,
    val finale: List<RhythmSound>,
) {
    val slots: Int get() = beats * slotsPerBeat

    /** Golpes de cada casilla, para buscarlos al sonar. */
    private val bySlot: Array<List<RhythmHit>> = Array(beats * slotsPerBeat) { slot -> hits.filter { it.slot == slot } }

    init {
        require(hits.all { it.slot in 0 until slots }) { "Hay golpes fuera de la vuelta" }
    }

    /** Golpes de la casilla [slot] contada desde el primer 1 (puede ser negativa: la entrada). */
    fun hitsAt(slot: Long): List<RhythmHit> = bySlot[Math.floorMod(slot, slots.toLong()).toInt()]

    /** Todos los sonidos que usa el patrón (para prepararlos). */
    val sounds: Set<RhythmSound> get() = (hits.map { it.sound } + finale).toSet()
}

object RhythmPatterns {
    const val BEAT_NAME = "beat"

    /**
     * Salsa en 8 tiempos (dos compases), en octavos:
     *
     * ```
     * tiempo      1 y 2 y 3 y 4 y | 5 y 6 y 7 y 8 y
     * clave 2-3   . . x . x . . . | x . . x . . x .
     * campana     x . x . x . x . | x . x . x . x .
     * conga       T p G p T p A A | T p G p T p A A   (T talón, p punta, G golpe seco, A abierto)
     * bajo        . . . x . . x . | . . . x . . x .
     * ```
     *
     * La clave 3-2 es la misma con los compases al revés. El bajo hace el tumbao en La menor
     * (Am–E): anticipa en el "y" del 2 y en el 4 la nota del acorde que viene.
     */
    fun salsa(clave: Clave = Clave.DEFAULT): RhythmPattern {
        val hits = mutableListOf<RhythmHit>()
        val claveSlots = listOf(2, 4, 8, 11, 14) // 2-3: 2, 3 | 5, 6y, 8
        for (slot in claveSlots) {
            val shifted = if (clave == Clave.SON_2_3) slot else (slot + 8) % 16
            hits += RhythmHit(shifted, RhythmSound.CLAVE, 0.95f)
        }
        for (beat in 0 until 8) {
            // Boca en 1, 3, 5, 7 y cuello en 2, 4, 6, 8; un poco más fuerte en el 1 y el 5.
            val sound = if (beat % 2 == 0) RhythmSound.BELL_LOW else RhythmSound.BELL_HIGH
            val gain = when (beat) {
                0, 4 -> 1f
                else -> if (beat % 2 == 0) 0.85f else 0.75f
            }
            hits += RhythmHit(beat * 2, sound, gain)
        }
        val conga = listOf(
            RhythmSound.CONGA_HEEL to 0.9f, RhythmSound.CONGA_TIP to 0.8f,
            RhythmSound.CONGA_SLAP to 0.9f, RhythmSound.CONGA_TIP to 0.75f,
            RhythmSound.CONGA_HEEL to 0.85f, RhythmSound.CONGA_TIP to 0.8f,
            RhythmSound.CONGA_OPEN to 0.95f, RhythmSound.TUMBA_OPEN to 0.95f,
        )
        for (bar in 0 until 2) {
            conga.forEachIndexed { index, (sound, gain) -> hits += RhythmHit(bar * 8 + index, sound, gain) }
        }
        hits += RhythmHit(3, RhythmSound.BASS_E3, 0.9f)
        hits += RhythmHit(6, RhythmSound.BASS_E2, 1f)
        hits += RhythmHit(11, RhythmSound.BASS_B2, 0.9f)
        hits += RhythmHit(14, RhythmSound.BASS_A2, 1f)
        return RhythmPattern(
            name = LessonRhythm.SALSA,
            beats = 8,
            slotsPerBeat = 2,
            hits = hits.sortedWith(compareBy({ it.slot }, { it.sound.ordinal })),
            finale = listOf(RhythmSound.CLAVE, RhythmSound.BELL_LOW, RhythmSound.CONGA_OPEN, RhythmSound.BASS_A2),
        )
    }

    /** Para estilos sin ritmo propio: la campana en cada tiempo, más fuerte en el 1 y el 5. */
    val BEAT: RhythmPattern = RhythmPattern(
        name = BEAT_NAME,
        beats = 8,
        slotsPerBeat = 1,
        hits = (0 until 8).map { beat ->
            if (beat == 0 || beat == 4) RhythmHit(beat, RhythmSound.BELL_LOW, 1f) else RhythmHit(beat, RhythmSound.BELL_HIGH, 0.7f)
        },
        finale = listOf(RhythmSound.BELL_LOW),
    )

    fun forRhythm(rhythm: LessonRhythm): RhythmPattern = when (rhythm.pattern) {
        LessonRhythm.SALSA -> salsa(rhythm.clave)
        else -> BEAT
    }
}
