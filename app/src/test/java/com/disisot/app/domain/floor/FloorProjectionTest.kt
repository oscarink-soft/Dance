package com.disisot.app.domain.floor

import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Con las lecciones de ejemplo: el piso medido debe caer bajo los pies del instructor. */
class FloorProjectionTest {

    private fun lesson(id: String): Lesson = runBlocking { AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson(id) }

    private val forwardBack = lesson("salsa-basico-adelante-atras")
    private val lateral = lesson("salsa-basico-lateral")

    private fun Lesson.footwork() = Footwork(requireNotNull(floor))

    /** Punto medio entre talón y punta del pie [foot] en el tiempo [beat], en píxeles del video. */
    private fun Lesson.sole(foot: Foot, beat: Double): Pair<Float, Float> {
        val frame = instructor!!.frameAt(firstCountMs + (beat * summary.beatMs).toLong())
        val (heel, toe) = if (foot == Foot.LEFT) {
            PoseLandmark.LEFT_HEEL to PoseLandmark.LEFT_FOOT_INDEX
        } else {
            PoseLandmark.RIGHT_HEEL to PoseLandmark.RIGHT_FOOT_INDEX
        }
        val video = instructor!!.video
        return (frame[heel].x + frame[toe].x) / 2f * video.width to (frame[heel].y + frame[toe].y) / 2f * video.height
    }

    @Test
    fun `la derecha de la persona queda a la izquierda de la imagen`() {
        val projection = FloorProjection.fit(forwardBack, forwardBack.instructor!!, forwardBack.footwork())
        assertTrue(projection.pxPerCmX < 0f)
        assertTrue(projection.pxPerCmY > 0f)
    }

    @Test
    fun `mide cuanto se aplasta el piso con los pasos adelante y atras`() {
        val projection = FloorProjection.fit(forwardBack, forwardBack.instructor!!, forwardBack.footwork())
        // El video de ejemplo: 16 cm adelante bajan el tobillo 28 px; 8 cm de lado son 42 px.
        val flattening = projection.pxPerCmY / -projection.pxPerCmX
        assertEquals(28f / 84f, flattening, 0.05f)
        assertEquals(FloorProjection.CAMERA_HEIGHT_CM / flattening, projection.depthCm, 1f)
    }

    @Test
    fun `cada pie cae sobre su lugar del piso`() {
        val footwork = forwardBack.footwork()
        val projection = FloorProjection.fit(forwardBack, forwardBack.instructor!!, footwork)
        val out = FloatArray(2)
        for (count in listOf(1, 3, 5, 7)) {
            val beat = count - 1 + 0.1
            val state = footwork.stateAt(beat)
            for (foot in Foot.entries) {
                val at = state.feet[foot]
                projection.project(at.x, at.y, out)
                val (x, y) = forwardBack.sole(foot, beat)
                assertEquals("x del pie $foot en el $count", x, out[0], 6f)
                assertEquals("y del pie $foot en el $count", y, out[1], 6f)
            }
        }
    }

    @Test
    fun `sin pasos adelante o atras usa el aplastamiento tipico`() {
        val projection = FloorProjection.fit(lateral, lateral.instructor!!, lateral.footwork())
        assertEquals(FloorProjection.DEFAULT_FLATTENING, projection.pxPerCmY / -projection.pxPerCmX, 0.001f)
        // De lado sí mide: 13 cm del paso lateral son 70 px en el video de ejemplo.
        assertEquals(-70f / 13f, projection.pxPerCmX, 0.6f)
    }

    @Test
    fun `lo que esta mas cerca de la camara se ve mas abajo y mas grande`() {
        val projection = FloorProjection(originX = 360f, originY = 1100f, pxPerCmX = -5f, pxPerCmY = 1.6f, depthCm = 300f)
        val near = FloatArray(2)
        val far = FloatArray(2)
        val origin = FloatArray(2)
        projection.project(20f, 40f, near)
        projection.project(20f, -40f, far)
        projection.project(0f, 0f, origin)
        assertEquals(360f, origin[0], 0.001f)
        assertEquals(1100f, origin[1], 0.001f)
        assertTrue(near[1] > origin[1] && far[1] < origin[1])
        assertTrue(kotlin.math.abs(near[0] - 360f) > kotlin.math.abs(far[0] - 360f))
        // Las líneas hacia el fondo se juntan, pero el piso nunca pasa al otro lado de la cámara.
        val behind = FloatArray(2)
        projection.project(0f, 1_000f, behind)
        assertTrue(behind[1].isFinite() && behind[1] > near[1])
    }
}
