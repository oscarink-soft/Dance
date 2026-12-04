package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateMeterTest {

    @Test
    fun `sin eventos marca cero`() {
        assertEquals(0f, RateMeter().perSecond(1_000), 0f)
    }

    @Test
    fun `treinta cuadros por segundo estables`() {
        val meter = RateMeter(windowMs = 2_000)
        var t = 0L
        repeat(120) { meter.mark(t); t += 33 }
        assertEquals(30.3f, meter.perSecond(t), 0.6f)
    }

    @Test
    fun `al arrancar usa el tiempo transcurrido y no la ventana completa`() {
        val meter = RateMeter(windowMs = 2_000)
        for (i in 0 until 10) meter.mark(i * 50L)
        assertEquals(20f, meter.perSecond(500), 0.5f)
    }

    @Test
    fun `si los cuadros se detienen la frecuencia cae a cero`() {
        val meter = RateMeter(windowMs = 2_000)
        repeat(30) { meter.mark(it * 33L) }
        assertEquals(0f, meter.perSecond(5_000), 0f)
    }

    @Test
    fun `promedio movil descarta las muestras viejas`() {
        val avg = RollingAverage(size = 3)
        listOf(100L, 10L, 20L, 30L).forEach(avg::add)
        assertEquals(20f, avg.average(), 0.001f)
    }

    @Test
    fun `linea de log en formato estable`() {
        val line = PerformanceStats(30f, 29.94f, 6.4f, 640, 360, 24.1f, 31.6f, PoseModel.FULL, InferenceDelegate.GPU, false).toLogLine()
        assertEquals("sensor=30.0 fps  analisis=29.9 fps  prep=6 ms  img=640x360  pose=24.1 fps  inferencia=32 ms  modelo=full  GPU", line)
    }

    @Test
    fun `cambia a lite solo tras tres segundos lentos seguidos`() {
        val policy = ModelFallbackPolicy(minPoseFps = 15f, sustainMs = 3_000, warmUpMs = 2_000)
        // Arranque: aunque vaya lento, no decide nada.
        assertFalse(policy.shouldFallBack(0, 5f))
        assertFalse(policy.shouldFallBack(1_500, 5f))
        // Lento desde 2 s.
        assertFalse(policy.shouldFallBack(2_000, 10f))
        assertFalse(policy.shouldFallBack(4_000, 10f))
        // Se recupera: el contador vuelve a cero.
        assertFalse(policy.shouldFallBack(4_500, 20f))
        assertFalse(policy.shouldFallBack(5_000, 12f))
        assertFalse(policy.shouldFallBack(7_500, 12f))
        assertTrue(policy.shouldFallBack(8_000, 12f))
    }
}
