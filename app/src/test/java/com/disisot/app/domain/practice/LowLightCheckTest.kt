package com.disisot.app.domain.practice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowLightCheckTest {

    private fun LowLightCheck.feed(fps: Float, fromMs: Long, durationMs: Long): Long {
        var t = fromMs
        while (t <= fromMs + durationMs) {
            update(fps, t)
            t += 500
        }
        return t
    }

    @Test
    fun `con buena luz no avisa`() {
        val check = LowLightCheck()
        check.feed(29f, 0, 10_000)
        assertFalse(check.lowLight)
    }

    @Test
    fun `avisa tras tres segundos lentos y se quita con luz`() {
        val check = LowLightCheck()
        check.feed(10f, 0, 2_500)
        assertFalse("aún no son 3 s", check.lowLight)
        var t = check.feed(10f, 3_000, 0)
        assertTrue(check.lowLight)
        // Entre 20 y 24 fps se mantiene (no parpadea).
        t = check.feed(22f, t, 5_000)
        assertTrue(check.lowLight)
        t = check.feed(28f, t, 2_000)
        assertTrue(check.lowLight)
        check.feed(28f, t, 1_000)
        assertFalse(check.lowLight)
    }

    @Test
    fun `sin medicion no cambia`() {
        val check = LowLightCheck()
        check.feed(10f, 0, 3_000)
        assertTrue(check.lowLight)
        check.feed(0f, 3_500, 10_000)
        assertTrue(check.lowLight)
        check.reset()
        assertFalse(check.lowLight)
    }

    @Test
    fun `un bache breve no avisa`() {
        val check = LowLightCheck()
        var t = check.feed(10f, 0, 2_000)
        t = check.feed(29f, t, 500)
        check.feed(10f, t, 2_000)
        assertFalse(check.lowLight)
    }
}
