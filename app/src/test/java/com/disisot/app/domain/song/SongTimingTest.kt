package com.disisot.app.domain.song

import com.disisot.app.testing.SharedFixtures
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTimingTest {

    @Test
    fun `cumple los casos de tiempo compartidos con el sitio`() {
        val cases = SharedFixtures.read("tiempos.json").getValue("casos").jsonArray
        var checked = 0
        for (element in cases) {
            val case = element.jsonObject
            val name = case.getValue("caso").jsonPrimitive.content
            val timing = timingOf(case.getValue("timing").jsonObject)
            val counts = case.getValue("countsPerCycle").jsonPrimitive.int
            for (point in case.getValue("puntos").jsonArray.map { it.jsonObject }) {
                val ms = point.getValue("ms").jsonPrimitive.double
                assertEquals("$name, ms=$ms: cuenta", point.getValue("count").jsonPrimitive.int, timing.countAt(ms, counts))
                point["beat"]?.jsonPrimitive?.double?.let { beat ->
                    assertEquals("$name, ms=$ms: tiempo", beat, timing.beatAt(ms), 1e-6)
                    assertEquals("$name, beat=$beat: instante", ms, timing.timeOfBeat(beat), 1e-3)
                }
                checked++
            }
        }
        assertTrue(checked >= 20)
    }

    @Test
    fun `el tempo que suena cambia en cada segmento`() {
        val timing = SongTiming(180.0, 1_000, listOf(TempoChange(5_000, 182.0), TempoChange(9_000, 176.0)))
        assertEquals(180.0, timing.bpmAt(0.0), 0.0)
        assertEquals(180.0, timing.bpmAt(4_999.0), 0.0)
        assertEquals(182.0, timing.bpmAt(5_000.0), 0.0)
        assertEquals(176.0, timing.bpmAt(20_000.0), 0.0)
    }

    @Test
    fun `ida y vuelta entre instante y tiempo en toda la cancion`() {
        val timing = SongTiming(181.3, 12_345, listOf(TempoChange(40_000, 183.7), TempoChange(70_000, 90.0)))
        var ms = 0.0
        while (ms < 120_000) {
            assertEquals(ms, timing.timeOfBeat(timing.beatAt(ms)), 1e-6)
            ms += 777.7
        }
    }

    @Test
    fun `justo en un tiempo la cuenta ya es la nueva aunque el redondeo quede corto`() {
        // 60000 / 180.5 no es exacto: el tiempo 10 cae en 3574.0997… ms.
        val timing = SongTiming(180.5, 250)
        assertEquals(3, timing.countAt(timing.timeOfBeat(10.0), 8))
    }

    private fun timingOf(json: JsonObject) = SongTiming(
        bpm = json.getValue("bpm").jsonPrimitive.double,
        firstOneMs = json.getValue("firstOneMs").jsonPrimitive.long,
        segments = json["segments"]?.jsonArray.orEmpty().map {
            val change = it.jsonObject
            TempoChange(change.getValue("fromMs").jsonPrimitive.long, change.getValue("bpm").jsonPrimitive.double)
        },
    )
}
