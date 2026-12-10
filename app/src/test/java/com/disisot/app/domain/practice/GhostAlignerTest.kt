package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostAlignerTest {

    /** Instructor en un video vertical 720×1280. */
    private val instructorPose = standingPose(centerX = 0.5f, top = 0.2f, bottom = 0.85f)
    private val instructorFrame = PoseFrame(0, instructorPose)
    private val reference = InstructorReference(
        videoWidth = 720,
        videoHeight = 1280,
        torsoPx = torsoLength(instructorPose, 720f, 1280f),
        meanHipXPx = midHip(instructorPose, 720f, 1280f).first,
        meanHipYPx = midHip(instructorPose, 720f, 1280f).second,
    )

    private fun user(centerX: Float, top: Float, bottom: Float, w: Int = 360, h: Int = 640) =
        DetectedPose(standingPose(centerX = centerX, top = top, bottom = bottom), w, h, 0, 0)

    private fun angleAt(l: List<Landmark>, a: PoseLandmark, b: PoseLandmark, c: PoseLandmark, w: Float, h: Float): Double {
        fun v(p: PoseLandmark, q: PoseLandmark) = Pair((l[p.ordinal].x - l[q.ordinal].x) * w, (l[p.ordinal].y - l[q.ordinal].y) * h)
        val (x1, y1) = v(a, b)
        val (x2, y2) = v(c, b)
        return Math.toDegrees(acos(((x1 * x2 + y1 * y2) / (hypot(x1, y1) * hypot(x2, y2))).toDouble()))
    }

    @Test
    fun `se ancla en la cadera del usuario y toma el tamano de su torso`() {
        val aligner = GhostAligner(reference)
        val u = user(centerX = 0.4f, top = 0.25f, bottom = 0.75f)
        aligner.observe(u, nowMs = 0)
        val ghost = aligner.place(instructorFrame, 360, 640, nowMs = 0)

        val (gx, gy) = midHip(ghost.landmarks, 360f, 640f)
        val (ux, uy) = midHip(u.landmarks, 360f, 640f)
        assertEquals(ux, gx, 0.5f)
        assertEquals(uy, gy, 0.5f)
        assertEquals(torsoLength(u.landmarks, 360f, 640f), torsoLength(ghost.landmarks, 360f, 640f), 0.5f)
    }

    @Test
    fun `respeta los angulos aunque video y camara tengan otra proporcion`() {
        // Codo doblado en el instructor.
        val bent = instructorPose.with(PoseLandmark.LEFT_WRIST) { it.copy(x = it.x + 0.08f, y = it.y - 0.1f) }
        val aligner = GhostAligner(reference)
        aligner.observe(user(0.5f, 0.15f, 0.85f, w = 640, h = 360), 0)
        val ghost = aligner.place(PoseFrame(0, bent), 640, 360, 0)

        val original = angleAt(bent, PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, 720f, 1280f)
        val placed = angleAt(ghost.landmarks, PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, 640f, 360f)
        assertEquals(original, placed, 0.01)
    }

    @Test
    fun `los pasos del instructor se ven como desplazamiento desde tu posicion`() {
        val aligner = GhostAligner(reference)
        val u = user(0.5f, 0.2f, 0.8f)
        aligner.observe(u, 0)
        val stepPx = 36f // el instructor se mueve 36 px a su izquierda en el video
        val stepped = instructorPose.map { it.copy(x = it.x + stepPx / 720f) }
        val ghost = aligner.place(PoseFrame(0, stepped), 360, 640, 0)

        val scale = torsoLength(u.landmarks, 360f, 640f) / reference.torsoPx
        val (gx, _) = midHip(ghost.landmarks, 360f, 640f)
        val (ux, _) = midHip(u.landmarks, 360f, 640f)
        assertEquals(stepPx * scale, gx - ux, 0.5f)
    }

    @Test
    fun `izquierda y derecha no se invierten`() {
        val aligner = GhostAligner(reference)
        aligner.observe(user(0.5f, 0.2f, 0.8f), 0)
        val ghost = aligner.place(instructorFrame, 360, 640, 0)
        // Convención: el lado izquierdo de la persona queda a la derecha de la imagen (x mayor).
        assertTrue(ghost[PoseLandmark.LEFT_WRIST].x > ghost[PoseLandmark.RIGHT_WRIST].x)
    }

    @Test
    fun `sin usuario la silueta queda al centro con tamano tipico`() {
        val ghost = GhostAligner(reference).place(instructorFrame, 360, 640, 0)
        val (gx, gy) = midHip(ghost.landmarks, 360f, 640f)
        assertEquals(180f, gx, 0.5f)
        assertEquals(640f * 0.49f, gy, 0.5f)
        assertEquals(640f * 0.19f, torsoLength(ghost.landmarks, 360f, 640f), 0.5f)
    }

    @Test
    fun `suaviza la posicion para que la silueta no tiemble`() {
        val aligner = GhostAligner(reference)
        aligner.observe(user(0.4f, 0.2f, 0.8f), 0)
        aligner.observe(user(0.6f, 0.2f, 0.8f), 100)
        val ghost = aligner.place(instructorFrame, 360, 640, 100)
        val (gx, _) = midHip(ghost.landmarks, 360f, 640f)
        val moved = (gx - 0.4f * 360f) / (0.2f * 360f)
        // En 100 ms con constante de 1.5 s solo recorre ~6 % del camino.
        assertTrue("recorrió $moved", moved in 0.03f..0.10f)
    }

    @Test
    fun `si deja de verte un rato vuelve al centro`() {
        val aligner = GhostAligner(reference)
        aligner.observe(user(0.3f, 0.2f, 0.8f), 0)
        val ghost = aligner.place(instructorFrame, 360, 640, nowMs = 3_500)
        val (gx, _) = midHip(ghost.landmarks, 360f, 640f)
        assertTrue(abs(gx - 180f) < 0.5f)
    }

    @Test
    fun `la referencia del instructor usa la mediana del torso y la cadera media`() {
        val frames = listOf(0.15f, 0.2f, 0.25f).mapIndexed { i, top -> PoseFrame(i * 33L, standingPose(top = top, bottom = 0.85f)) }
        val lesson = com.disisot.app.domain.model.Lesson(
            summary = com.disisot.app.domain.model.LessonSummary(
                "x", 1, "salsa", com.disisot.app.domain.model.LessonLevel.BEGINNER,
                com.disisot.app.domain.model.LocalizedText.of("x"), com.disisot.app.domain.model.LocalizedText.of(""),
                100, 8, setOf(1, 2, 3, 5, 6, 7),
            ),
            folder = "lessons/x",
            firstCountMs = 0,
            video = com.disisot.app.domain.model.LessonVideo("video.mp4", 720, 1280, mirrored = false),
            sourceKind = "synthetic",
            fps = 30,
            frames = frames,
        )
        val ref = InstructorReference.from(lesson)
        assertEquals(torsoLength(frames[1].landmarks, 720f, 1280f), ref.torsoPx, 0.01f)
        assertEquals(frames.map { midHip(it.landmarks, 720f, 1280f).second }.average().toFloat(), ref.meanHipYPx, 0.01f)
    }

    @Test
    fun `la colocacion lleva cualquier punto del video igual que la silueta`() {
        val aligner = GhostAligner(reference)
        aligner.observe(user(centerX = 0.4f, top = 0.25f, bottom = 0.75f), nowMs = 0)
        val placement = aligner.placement(360, 640, nowMs = 0)
        val ghost = placement.place(instructorFrame, nowMs = 0)
        for (landmark in listOf(PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_HEEL, PoseLandmark.NOSE)) {
            val l = instructorFrame[landmark]
            assertEquals(ghost.landmarks[landmark.ordinal].x * 360f, placement.imageX(l.x * 720f), 0.01f)
            assertEquals(ghost.landmarks[landmark.ordinal].y * 640f, placement.imageY(l.y * 1280f), 0.01f)
        }
    }
}
