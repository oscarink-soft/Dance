package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateChoiceTest {

    @Test
    fun `prefiere treinta fijos frente a rangos que bajan en poca luz`() {
        assertEquals(30..30, chooseFrameRateRange(listOf(7..30, 15..30, 30..30, 24..24)))
    }

    @Test
    fun `sin treinta fijos toma el minimo mas alto que llegue a treinta`() {
        assertEquals(20..30, chooseFrameRateRange(listOf(7..30, 20..30, 15..15)))
    }

    @Test
    fun `si ninguno llega a treinta toma el mas rapido`() {
        assertEquals(24..24, chooseFrameRateRange(listOf(15..15, 10..24, 24..24)))
    }

    @Test
    fun `si todos pasan de treinta toma el mas cercano`() {
        assertEquals(30..60, chooseFrameRateRange(listOf(60..120, 30..60)))
    }

    @Test
    fun `sin informacion no pide nada`() {
        assertNull(chooseFrameRateRange(emptyList()))
    }
}
