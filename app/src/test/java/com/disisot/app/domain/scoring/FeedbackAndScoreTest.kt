package com.disisot.app.domain.scoring

import com.disisot.app.domain.model.Bone
import com.disisot.app.domain.model.BodyPart
import com.disisot.app.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedbackAndScoreTest {

    private fun comparison(posture: Float, arms: Float) = Comparison(
        FloatArray(BodyAngle.COUNT) { if (BodyAngle.entries[it].group == AngleGroup.ARMS) arms else posture },
        offsetMs = 0,
    )

    private fun FeedbackSmoother.feed(c: Comparison, fromMs: Long, durationMs: Long): Long {
        var t = fromMs
        while (t < fromMs + durationMs) {
            update(c, t)
            t += 33
        }
        return t
    }

    @Test
    fun `colores por umbral verde amarillo rosa`() {
        val smoother = FeedbackSmoother()
        smoother.update(comparison(posture = 10f, arms = 30f), 0)
        val m = smoother.matches(0)
        assertEquals(Match.GOOD, m[BodyAngle.TORSO_TILT])
        assertEquals(Match.CLOSE, m[BodyAngle.LEFT_ELBOW_ANGLE])
        smoother.reset()
        smoother.update(comparison(posture = 50f, arms = Float.NaN), 0)
        assertEquals(Match.OFF, smoother.matches(0)[BodyAngle.LEFT_KNEE_ANGLE])
        assertEquals(Match.UNKNOWN, smoother.matches(0)[BodyAngle.LEFT_ELBOW_ANGLE])
    }

    @Test
    fun `un error de un solo cuadro no pinta de rosa`() {
        val smoother = FeedbackSmoother()
        val t = smoother.feed(comparison(10f, 10f), 0, 1_000)
        smoother.update(comparison(10f, 90f), t)
        assertNotEquals(Match.OFF, smoother.matches(t)[BodyAngle.LEFT_SHOULDER_ANGLE])
        // Si el error se mantiene, a los ~0.3 s ya se marca.
        val later = smoother.feed(comparison(10f, 90f), t + 33, 300)
        assertEquals(Match.OFF, smoother.matches(later)[BodyAngle.LEFT_SHOULDER_ANGLE])
    }

    @Test
    fun `lo que deja de verse vuelve a desconocido`() {
        val smoother = FeedbackSmoother()
        smoother.update(comparison(10f, 10f), 0)
        assertEquals(Match.GOOD, smoother.matches(400)[BodyAngle.TORSO_TILT])
        assertEquals(Match.UNKNOWN, smoother.matches(600)[BodyAngle.TORSO_TILT])
    }

    @Test
    fun `cada hueso toma el color de su articulacion`() {
        val smoother = FeedbackSmoother()
        smoother.update(comparison(posture = 5f, arms = 70f), 0)
        val m = smoother.matches(0)
        assertEquals(Match.OFF, m.forBone(Bone(PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, BodyPart.LEFT_ARM)))
        assertEquals(Match.GOOD, m.forBone(Bone(PoseLandmark.RIGHT_ANKLE, PoseLandmark.RIGHT_FOOT_INDEX, BodyPart.RIGHT_LEG)))
        assertEquals(Match.UNKNOWN, m.forBone(Bone(PoseLandmark.NOSE, PoseLandmark.LEFT_EAR, BodyPart.HEAD)))
    }

    @Test
    fun `similitud lineal entre quince y sesenta grados`() {
        val keeper = ScoreKeeper()
        assertEquals(1f, keeper.similarity(0f), 0.001f)
        assertEquals(1f, keeper.similarity(15f), 0.001f)
        assertEquals(0.5f, keeper.similarity(37.5f), 0.001f)
        assertEquals(0f, keeper.similarity(60f), 0.001f)
        assertEquals(0f, keeper.similarity(120f), 0.001f)
    }

    @Test
    fun `igual al instructor da cien`() {
        val keeper = ScoreKeeper()
        repeat(30) { keeper.add(comparison(5f, 12f)) }
        assertEquals(PracticeScore(overall = 100, posture = 100, arms = 100), keeper.score())
        assertNull(keeper.score()!!.weakest)
    }

    @Test
    fun `brazos mal y postura bien`() {
        val keeper = ScoreKeeper()
        repeat(30) { keeper.add(comparison(posture = 10f, arms = 90f)) }
        val score = keeper.score()!!
        assertEquals(100, score.posture)
        assertEquals(0, score.arms)
        assertEquals(50, score.overall)
        assertEquals(AngleGroup.ARMS, score.weakest)
    }

    @Test
    fun `el puntaje es el promedio de toda la practica`() {
        val keeper = ScoreKeeper()
        repeat(20) { keeper.add(comparison(10f, 10f)) }
        repeat(20) { keeper.add(comparison(37.5f, 37.5f)) }
        assertEquals(75, keeper.score()!!.overall)
    }

    @Test
    fun `brazos que nunca se vieron no cuentan`() {
        val keeper = ScoreKeeper()
        repeat(30) { keeper.add(comparison(posture = 37.5f, arms = Float.NaN)) }
        assertEquals(PracticeScore(overall = 50, posture = 50, arms = null), keeper.score())
    }

    @Test
    fun `con muy pocas muestras no hay puntaje y reiniciar lo borra`() {
        val keeper = ScoreKeeper()
        repeat(19) { keeper.add(comparison(0f, 0f)) }
        assertNull(keeper.score())
        keeper.add(comparison(0f, 0f))
        assertEquals(100, keeper.score()!!.overall)
        keeper.reset()
        assertNull(keeper.score())
    }
}
