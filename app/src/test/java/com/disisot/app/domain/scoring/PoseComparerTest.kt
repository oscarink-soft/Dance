package com.disisot.app.domain.scoring

import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseComparerTest {

    private val loop = 4_800L

    // Cuadros del instructor cada 30 ms: 0, 30, 60… Los tiempos de las pruebas caen en esa grilla.
    private val times = LongArray((loop / 30).toInt()) { it * 30L }

    /** Instructor de prueba: cada ángulo crece 1° cada 10 ms (un brazo que sube sin parar). */
    private fun angleAt(t: Long) = (Math.floorMod(t, loop) / 10f) - 180f
    private val reference = Array(times.size) { i -> FloatArray(BodyAngle.COUNT) { angleAt(times[i]) } }
    private val comparer = PoseComparer(times, reference, loop)

    private fun userAt(t: Long) = FloatArray(BodyAngle.COUNT) { angleAt(t) }

    @Test
    fun `ir un poco detras del instructor no cuenta como error`() {
        val c = comparer.compare(userAt(1_770), lessonTimeMs = 2_010, speed = 1f)!!
        assertEquals(-240L, c.offsetMs)
        for (a in BodyAngle.entries) assertEquals(0f, c[a], 0.01f)
    }

    @Test
    fun `ir un segundo tarde si cuenta como error`() {
        val c = comparer.compare(userAt(1_000), lessonTimeMs = 2_000, speed = 1f)!!
        assertEquals(-380L, c.offsetMs) // el cuadro más viejo dentro de la ventana de 400 ms
        assertEquals(62f, c[BodyAngle.LEFT_ELBOW_ANGLE], 0.01f)
    }

    @Test
    fun `a media velocidad la ventana se acorta en tiempo de leccion`() {
        // 300 ms de lección a 0.5× son 600 ms reales: más de lo que se tolera.
        val c = comparer.compare(userAt(1_710), lessonTimeMs = 2_010, speed = 0.5f)!!
        assertTrue(c[BodyAngle.TORSO_TILT] > 5f)
        val ok = comparer.compare(userAt(1_860), lessonTimeMs = 2_010, speed = 0.5f)!!
        assertEquals(0f, ok[BodyAngle.TORSO_TILT], 0.01f)
    }

    @Test
    fun `busca tambien al otro lado del cruce del bucle`() {
        val c = comparer.compare(userAt(loop - 120), lessonTimeMs = 30, speed = 1f)!!
        assertEquals(-150L, c.offsetMs)
        assertEquals(0f, c[BodyAngle.SHOULDER_LINE], 0.01f)
    }

    @Test
    fun `si el instructor esta quieto se queda con el mismo instante`() {
        val still = Array(times.size) { FloatArray(BodyAngle.COUNT) { 10f } }
        val c = PoseComparer(times, still, loop).compare(FloatArray(BodyAngle.COUNT) { 12f }, 2_015, 1f)!!
        assertEquals(-5L, c.offsetMs)
        assertEquals(2f, c[BodyAngle.TORSO_TILT], 0.01f)
    }

    @Test
    fun `sin angulos medibles no hay comparacion`() {
        assertNull(comparer.compare(FloatArray(BodyAngle.COUNT) { Float.NaN }, 2_000, 1f))
        val partial = userAt(2_000).also { it[BodyAngle.LEFT_KNEE_ANGLE.ordinal] = Float.NaN }
        assertTrue(comparer.compare(partial, 2_000, 1f)!![BodyAngle.LEFT_KNEE_ANGLE].isNaN())
    }

    @Test
    fun `la diferencia cruza los 180 grados por el camino corto`() {
        val ref = arrayOf(FloatArray(BodyAngle.COUNT) { 175f })
        val c = PoseComparer(longArrayOf(0), ref, 1_000).compare(FloatArray(BodyAngle.COUNT) { -175f }, 0, 1f)!!
        assertEquals(10f, c[BodyAngle.TORSO_TILT], 0.01f)
    }

    @Test
    fun `con la leccion real tu pose en la camara coincide con la del instructor`() {
        val lesson = runBlocking { AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS)).lesson("salsa-basico-lateral") }
        val real = PoseComparer.forInstructor(lesson.instructor!!)
        for (t in longArrayOf(300, 1_250, 3_100)) {
            // La misma pose vista por una cámara horizontal, más lejos y a un lado.
            val frame = lesson.instructor!!.frameAt(t)
            val k = (720f / 1280f) * (360f / 640f)
            val camera = frame.landmarks.map { it.copy(x = 0.4f + (it.x - 0.5f) * k * 0.8f, y = 0.55f + (it.y - 0.5f) * 0.8f) }
            val c = real.compare(JointAngles.measure(camera, 640f, 360f), lessonTimeMs = t, speed = 1f)!!
            for (a in BodyAngle.entries) assertEquals("$t ms, ${a.name}", 0f, c[a], 0.5f)
        }
    }
}
