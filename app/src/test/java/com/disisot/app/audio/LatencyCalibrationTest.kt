package com.disisot.app.audio

import com.disisot.app.audio.LatencyCalibration.Result
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LatencyCalibrationTest {

    private val period = LatencyCalibration.PERIOD_MS
    private val first = 10_000.0

    /** 16 toques [lagMs] después de cada clave, con [jitterMs] de imprecisión humana. */
    private fun taps(lagMs: Double, jitterMs: Double = 15.0, seed: Int = 3): MutableList<Long> {
        val random = Random(seed)
        return (0 until 16).map { beat ->
            (first + beat * period + lagMs + (random.nextDouble() * 2 - 1) * jitterMs).toLong()
        }.toMutableList()
    }

    @Test
    fun `mide el atraso de la bocina`() {
        for (lag in listOf(0.0, 35.0, 180.0, 420.0, -60.0)) {
            val result = LatencyCalibration.analyze(taps(lag), first)
            assertTrue("$lag: $result", result is Result.Measured)
            assertEquals(lag, (result as Result.Measured).offsetMs.toDouble(), 8.0)
            assertEquals(16, result.used)
        }
    }

    @Test
    fun `descarta toques sueltos que se apartan`() {
        val list = taps(180.0)
        list[3] = list[3] + 260 // se distrajo
        list[9] = list[9] - 150 // tocó antes de tiempo
        list[12] = list[12] + 90
        val result = LatencyCalibration.analyze(list, first) as Result.Measured
        assertEquals(180.0, result.offsetMs.toDouble(), 8.0)
        assertEquals(13, result.used)
    }

    @Test
    fun `no importa si se salta un tiempo o toca dos veces el mismo`() {
        val list = taps(120.0)
        list.removeAt(5)
        list.add(list[7] + 12)
        val result = LatencyCalibration.analyze(list.sorted(), first) as Result.Measured
        assertEquals(120.0, result.offsetMs.toDouble(), 8.0)
    }

    @Test
    fun `si los toques no son parejos pide repetir`() {
        val random = Random(5)
        val wild = (0 until 16).map { (first + it * period + random.nextDouble() * 500).toLong() }
        assertTrue(LatencyCalibration.analyze(wild, first) is Result.Uneven)
        assertTrue(LatencyCalibration.analyze(taps(100.0).take(6), first) is Result.Uneven)
        assertTrue(LatencyCalibration.analyze(emptyList(), first) is Result.Uneven)
    }
}
