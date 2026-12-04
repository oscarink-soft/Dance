package com.disisot.app.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportMapperTest {

    private val delta = 0.01f

    @Test
    fun `misma proporcion sin espejo es una escala directa`() {
        val m = ViewportMapper(640, 360, 1280f, 720f, mirrored = false)
        val p = m.toView(0.25f, 0.5f)
        assertEquals(320f, p.x, delta)
        assertEquals(360f, p.y, delta)
        assertEquals(NormalizedRect.FULL, m.visibleRegion)
    }

    @Test
    fun `en espejo la izquierda de la imagen queda a la derecha`() {
        val m = ViewportMapper(640, 360, 1280f, 720f, mirrored = true)
        assertEquals(960f, m.toView(0.25f, 0.5f).x, delta)
        assertEquals(1280f, m.toView(0f, 0f).x, delta)
    }

    @Test
    fun `imagen 16 a 9 vertical en pantalla mas alta recorta los lados`() {
        // 360x640 en una vista de 412x915 (proporción 0.45): la imagen escala por alto.
        val m = ViewportMapper(360, 640, 412f, 915f, mirrored = false)
        val scale = 915f / 640f
        val offsetX = (412f - 360f * scale) / 2f
        assertEquals(offsetX, m.toView(0f, 0f).x, delta)
        assertEquals(0f, m.toView(0f, 0f).y, delta)
        assertEquals(915f, m.toView(0f, 1f).y, delta)
        // El centro de la imagen sigue en el centro de la vista.
        assertEquals(206f, m.toView(0.5f, 0.5f).x, delta)

        val visible = m.visibleRegion
        val margin = -offsetX / (360f * scale)
        assertEquals(margin, visible.left, 0.001f)
        assertEquals(1f - margin, visible.right, 0.001f)
        assertEquals(0f, visible.top, 0.001f)
        assertEquals(1f, visible.bottom, 0.001f)
    }

    @Test
    fun `imagen horizontal en televisor 4 a 3 recorta los lados`() {
        val m = ViewportMapper(640, 360, 800f, 600f, mirrored = true)
        val visible = m.visibleRegion
        // Escala por alto (600/360); el ancho visible es 800 de 1066.7.
        assertEquals(0.125f, visible.left, 0.001f)
        assertEquals(0.875f, visible.right, 0.001f)
        // Un punto en el borde visible izquierdo de la imagen aparece en el borde derecho de la vista.
        assertEquals(800f, m.toView(visible.left, 0.5f).x, 0.1f)
    }

    @Test
    fun `imagen vertical en pantalla horizontal recorta arriba y abajo`() {
        val m = ViewportMapper(360, 640, 960f, 540f, mirrored = false)
        val visible = m.visibleRegion
        assertEquals(0f, visible.left, 0.001f)
        assertEquals(1f, visible.right, 0.001f)
        // Escala por ancho: alto escalado 1706.7, se ven 540.
        val margin = (1706.6667f - 540f) / 2f / 1706.6667f
        assertEquals(margin, visible.top, 0.001f)
        assertEquals(1f - margin, visible.bottom, 0.001f)
    }
}
