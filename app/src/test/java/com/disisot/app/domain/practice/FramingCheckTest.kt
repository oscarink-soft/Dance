package com.disisot.app.domain.practice

import com.disisot.app.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Test

class FramingCheckTest {

    private val check = FramingCheck()

    @Test
    fun `sin persona detectada pide colocarse frente a la camara`() {
        assertEquals(FramingStatus.NO_PERSON, check.evaluate(null))
        assertEquals(FramingStatus.NO_PERSON, check.evaluate(standingPose(visibility = 0.2f)))
    }

    @Test
    fun `cuerpo completo y centrado esta listo`() {
        assertEquals(FramingStatus.OK, check.evaluate(standingPose()))
    }

    @Test
    fun `pies fuera de la imagen pide alejarse`() {
        assertEquals(FramingStatus.MOVE_BACK, check.evaluate(standingPose(top = 0.2f, bottom = 1.05f)))
    }

    @Test
    fun `tobillos poco visibles pide alejarse`() {
        val pose = standingPose()
            .with(PoseLandmark.LEFT_ANKLE) { it.copy(visibility = 0.1f) }
        assertEquals(FramingStatus.MOVE_BACK, check.evaluate(pose))
    }

    @Test
    fun `cabeza cortada pide alejarse`() {
        assertEquals(FramingStatus.MOVE_BACK, check.evaluate(standingPose(top = 0.005f, bottom = 0.9f)))
    }

    @Test
    fun `cuerpo pegado a un lado pide ir al centro`() {
        assertEquals(FramingStatus.MOVE_TO_CENTER, check.evaluate(standingPose(centerX = 0.95f)))
    }

    @Test
    fun `cuerpo muy pequeno pide acercarse`() {
        assertEquals(FramingStatus.MOVE_CLOSER, check.evaluate(standingPose(top = 0.45f, bottom = 0.75f)))
    }

    @Test
    fun `solo cuenta la parte visible despues del recorte`() {
        // Imagen vertical: la pantalla recorta 10 % a cada lado. Un cuerpo centrado en x = 0.85 entra en la
        // imagen, pero en la pantalla queda cortado.
        val visible = NormalizedRect(0.1f, 0f, 0.9f, 1f)
        val pose = standingPose(centerX = 0.85f)
        assertEquals(FramingStatus.OK, check.evaluate(pose))
        assertEquals(FramingStatus.MOVE_TO_CENTER, check.evaluate(pose, visible))
    }

    @Test
    fun `aviso estable no parpadea por un cuadro suelto`() {
        val stable = StableValue(FramingStatus.OK, holdMs = 600)
        assertEquals(FramingStatus.OK, stable.update(FramingStatus.MOVE_BACK, 0))
        assertEquals(FramingStatus.OK, stable.update(FramingStatus.OK, 100))
        assertEquals(FramingStatus.OK, stable.update(FramingStatus.MOVE_BACK, 200))
        assertEquals(FramingStatus.OK, stable.update(FramingStatus.MOVE_BACK, 700))
        assertEquals(FramingStatus.MOVE_BACK, stable.update(FramingStatus.MOVE_BACK, 800))
    }
}
