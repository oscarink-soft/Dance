package com.disisot.app.domain.scoring

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.model.Skeleton
import com.disisot.app.domain.practice.standingPose
import com.disisot.app.domain.practice.with
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JointAnglesTest {

    private val pose = standingPose()

    private fun List<Landmark>.at(landmark: PoseLandmark, x: Float, y: Float) = with(landmark) { it.copy(x = x, y = y) }

    /** Brazo izquierdo estirado hacia el lado (horizontal) desde el hombro. */
    private fun armOut(): List<Landmark> {
        val shoulder = pose[PoseLandmark.LEFT_SHOULDER.ordinal]
        return pose
            .at(PoseLandmark.LEFT_ELBOW, shoulder.x + 0.12f, shoulder.y)
            .at(PoseLandmark.LEFT_WRIST, shoulder.x + 0.24f, shoulder.y)
    }

    @Test
    fun `de pie y derecho el torso y los hombros no tienen inclinacion`() {
        val angles = JointAngles.measure(pose, 1000f, 1000f)
        assertEquals(0f, angles[BodyAngle.TORSO_TILT.ordinal], 0.01f)
        assertEquals(0f, angles[BodyAngle.SHOULDER_LINE.ordinal], 0.01f)
    }

    @Test
    fun `brazo al costado contra brazo extendido`() {
        val down = JointAngles.measure(pose, 1000f, 1000f)
        val out = JointAngles.measure(armOut(), 1000f, 1000f)
        // Hacia abajo el brazo casi sigue al costado; extendido forma unos 90°.
        assertTrue(abs(down[BodyAngle.LEFT_SHOULDER_ANGLE.ordinal]) < 20f)
        assertEquals(90f, abs(out[BodyAngle.LEFT_SHOULDER_ANGLE.ordinal]), 8f)
        // Codo estirado: el antebrazo sigue al brazo.
        assertEquals(0f, out[BodyAngle.LEFT_ELBOW_ANGLE.ordinal], 0.01f)
        // El brazo derecho no cambió.
        assertEquals(down[BodyAngle.RIGHT_SHOULDER_ANGLE.ordinal], out[BodyAngle.RIGHT_SHOULDER_ANGLE.ordinal], 0.01f)
    }

    @Test
    fun `codo doblado hacia arriba mide noventa grados con signo`() {
        val shoulder = pose[PoseLandmark.LEFT_SHOULDER.ordinal]
        val up = armOut().at(PoseLandmark.LEFT_WRIST, shoulder.x + 0.12f, shoulder.y - 0.12f)
        val down = armOut().at(PoseLandmark.LEFT_WRIST, shoulder.x + 0.12f, shoulder.y + 0.12f)
        val upAngle = JointAngles.measure(up, 1000f, 1000f)[BodyAngle.LEFT_ELBOW_ANGLE.ordinal]
        val downAngle = JointAngles.measure(down, 1000f, 1000f)[BodyAngle.LEFT_ELBOW_ANGLE.ordinal]
        assertEquals(90f, abs(upAngle), 0.01f)
        assertEquals(90f, abs(downAngle), 0.01f)
        assertTrue("arriba y abajo tienen signo contrario", upAngle * downAngle < 0f)
    }

    @Test
    fun `no cambian con la distancia ni con la posicion en la imagen`() {
        val near = JointAngles.measure(armOut(), 360f, 640f)
        val farAndAside = armOut().map { it.copy(x = 0.3f + (it.x - 0.5f) * 0.5f, y = 0.4f + (it.y - 0.5f) * 0.5f) }
        val far = JointAngles.measure(farAndAside, 360f, 640f)
        for (a in BodyAngle.entries) assertEquals(a.name, near[a.ordinal], far[a.ordinal], 0.01f)
    }

    @Test
    fun `la misma postura en una imagen vertical y una horizontal mide igual`() {
        // Video del instructor 720 × 1280 y cámara horizontal 640 × 360 con la persona más chica.
        val video = JointAngles.measure(armOut(), 720f, 1280f)
        val k = (720f / 1280f) * (360f / 640f)
        val landscape = armOut().map { it.copy(x = 0.5f + (it.x - 0.5f) * k) }
        val camera = JointAngles.measure(landscape, 640f, 360f)
        for (a in BodyAngle.entries) assertEquals(a.name, video[a.ordinal], camera[a.ordinal], 0.05f)
    }

    @Test
    fun `un punto que no se ve anula solo los angulos que lo usan`() {
        val hidden = pose.with(PoseLandmark.LEFT_WRIST) { it.copy(visibility = 0.2f) }
        val angles = JointAngles.measure(hidden, 1000f, 1000f)
        assertTrue(angles[BodyAngle.LEFT_ELBOW_ANGLE.ordinal].isNaN())
        assertFalse(angles[BodyAngle.LEFT_SHOULDER_ANGLE.ordinal].isNaN())
        assertFalse(angles[BodyAngle.RIGHT_ELBOW_ANGLE.ordinal].isNaN())
    }

    @Test
    fun `todo hueso del esqueleto tiene un angulo que le da color`() {
        for (bone in Skeleton.bones) assertNotNull("${bone.from}-${bone.to}", BodyAngle.forBone(bone))
        val arms = Skeleton.bones.mapNotNull(BodyAngle::forBone).filter { it.group == AngleGroup.ARMS }
        assertEquals(4, arms.size)
    }

    @Test
    fun `angulos en el rango de menos 180 a 180`() {
        assertEquals(-170f, wrapDegrees(190f), 0.001f)
        assertEquals(180f, wrapDegrees(-180f), 0.001f)
        assertEquals(180f, wrapDegrees(540f), 0.001f)
        assertEquals(-10f, wrapDegrees(-370f), 0.001f)
    }
}
