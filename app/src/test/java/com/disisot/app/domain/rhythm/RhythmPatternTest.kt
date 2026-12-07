package com.disisot.app.domain.rhythm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RhythmPatternTest {

    /** Casillas (octavos desde el 1) en las que suena [sound]. */
    private fun RhythmPattern.slotsOf(vararg sounds: RhythmSound) =
        hits.filter { it.sound in sounds }.map { it.slot }.sorted()

    @Test
    fun `clave 2-3 en 2 y 3 y luego 5 6y 8`() {
        assertEquals(listOf(2, 4, 8, 11, 14), RhythmPatterns.salsa(Clave.SON_2_3).slotsOf(RhythmSound.CLAVE))
    }

    @Test
    fun `clave 3-2 con los compases al reves 1 2y 4 y luego 6 7`() {
        assertEquals(listOf(0, 3, 6, 10, 12), RhythmPatterns.salsa(Clave.SON_3_2).slotsOf(RhythmSound.CLAVE))
    }

    @Test
    fun `campana en cada tiempo, conga en cada octavo y bajo anticipado`() {
        val salsa = RhythmPatterns.salsa()
        assertEquals((0 until 16 step 2).toList(), salsa.slotsOf(RhythmSound.BELL_LOW, RhythmSound.BELL_HIGH))
        assertEquals(listOf(0, 4, 8, 12), salsa.slotsOf(RhythmSound.CONGA_HEEL))
        assertEquals(listOf(2, 10), salsa.slotsOf(RhythmSound.CONGA_SLAP))
        assertEquals(listOf(6, 14), salsa.slotsOf(RhythmSound.CONGA_OPEN))
        assertEquals(listOf(7, 15), salsa.slotsOf(RhythmSound.TUMBA_OPEN))
        assertEquals(listOf(1, 3, 5, 9, 11, 13), salsa.slotsOf(RhythmSound.CONGA_TIP))
        val bass = salsa.hits.filter { it.sound.bass }.sortedBy { it.slot }
        assertEquals(listOf(3, 6, 11, 14), bass.map { it.slot })
        assertEquals(listOf(RhythmSound.BASS_E3, RhythmSound.BASS_E2, RhythmSound.BASS_B2, RhythmSound.BASS_A2), bass.map { it.sound })
    }

    @Test
    fun `las casillas de la entrada y de otras vueltas se repiten`() {
        val salsa = RhythmPatterns.salsa()
        assertEquals(salsa.hitsAt(2), salsa.hitsAt(-14))
        assertEquals(salsa.hitsAt(0), salsa.hitsAt(32))
        assertEquals(16, salsa.slots)
    }

    @Test
    fun `otros estilos llevan campana en cada tiempo con acento en 1 y 5`() {
        val beat = RhythmPatterns.forRhythm(LessonRhythm.defaultFor("bachata"))
        assertEquals(8, beat.slots)
        assertEquals(listOf(0, 4), beat.hits.filter { it.gain == 1f }.map { it.slot })
        assertTrue(beat.hits.all { it.sound == RhythmSound.BELL_LOW || it.sound == RhythmSound.BELL_HIGH })
        assertEquals(LessonRhythm.SALSA, RhythmPatterns.forRhythm(LessonRhythm.defaultFor("salsa")).name)
    }

    @Test
    fun `lee el sentido de la clave`() {
        assertEquals(Clave.SON_2_3, Clave.parse("2-3"))
        assertEquals(Clave.SON_3_2, Clave.parse(" 3-2 "))
        assertNull(Clave.parse("rumba"))
    }
}
