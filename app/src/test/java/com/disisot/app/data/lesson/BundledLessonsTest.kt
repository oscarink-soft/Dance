package com.disisot.app.data.lesson

import com.disisot.app.domain.floor.Foot
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.testing.DirectoryAssetSource
import com.disisot.app.testing.MAIN_ASSETS
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sign

/** Valida las lecciones que se distribuyen dentro de la app (assets/lessons). */
class BundledLessonsTest {

    @Test
    fun `todas las lecciones incluidas se leen sin problemas`() = runTest {
        val repo = AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS), ioDispatcher = StandardTestDispatcher(testScheduler))
        val catalog = repo.catalog()

        assertTrue("Problemas: ${catalog.problems}", catalog.problems.isEmpty())
        assertTrue(catalog.lessons.map { it.id }.containsAll(listOf("salsa-basico-adelante-atras", "salsa-basico-lateral")))
        assertEquals("ids repetidos", catalog.lessons.size, catalog.lessons.map { it.id }.toSet().size)

        for (summary in catalog.lessons) {
            val lesson = repo.lesson(summary.id)
            // Las lecciones incluidas traen instructor; las de solo pasos llegan de la comunidad.
            val instructor = requireNotNull(lesson.instructor) { "${summary.id} no trae instructor" }
            assertTrue(instructor.frames.all { it.landmarks.size == PoseLandmark.COUNT })
            // Las sintéticas quedan dentro de la imagen; MediaPipe puede ubicar fuera un pie que no se ve.
            val range = if (instructor.sourceKind == "synthetic") 0f..1f else -1f..2f
            assertTrue(summary.id, instructor.frames.all { frame -> frame.landmarks.all { it.x in range && it.y in range } })
            // Una vuelta de la secuencia dura lo mismo que los 8 tiempos a ese bpm (±1 cuadro).
            val frameMs = 1000.0 / instructor.fps
            assertTrue(abs(instructor.durationMs + frameMs - summary.cycleDurationMs) <= frameMs)
            assertTrue("Falta ${instructor.video.file}", File(MAIN_ASSETS, "${lesson.folder}/${instructor.video.file}").isFile)
        }
    }

    /**
     * En las lecciones sintéticas, cada paso de la vista superior va hacia el mismo lado que el
     * tobillo del instructor: adelante = más cerca de la cámara (z menor); hacia su derecha = x
     * menor en la imagen. (En las extraídas de video la profundidad de MediaPipe es aproximada:
     * su vista superior se revisa a mano.)
     */
    @Test
    fun `la vista superior coincide con los pies del instructor`() = runTest {
        val repo = AssetLessonRepository(DirectoryAssetSource(MAIN_ASSETS), ioDispatcher = StandardTestDispatcher(testScheduler))
        for (summary in repo.catalog().lessons) {
            val lesson = repo.lesson(summary.id)
            if (lesson.instructor!!.sourceKind != "synthetic") continue
            val plan = requireNotNull(lesson.floor) { "${summary.id} no trae los pasos vistos desde arriba" }
            fun timeOf(count: Int) = lesson.firstCountMs + ((count - 1) * summary.beatMs).toLong()
            val rest = lesson.instructor!!.frameAt(timeOf(4)) // pausa: los dos pies en su lugar
            for (step in plan.steps) {
                val to = step.to ?: continue
                val ankle = if (step.foot == Foot.LEFT) PoseLandmark.LEFT_ANKLE else PoseLandmark.RIGHT_ANKLE
                val landed = lesson.instructor!!.frameAt(timeOf(step.count))[ankle]
                val start = plan.start[step.foot]
                val where = "${summary.id}, tiempo ${step.count}"
                if (abs(to.y - start.y) >= 4f) {
                    assertEquals("$where: adelante/atrás", (to.y - start.y).sign, -(landed.z - rest[ankle].z).sign)
                }
                if (abs(to.x - start.x) >= 4f) {
                    assertEquals("$where: hacia los lados", (to.x - start.x).sign, -(landed.x - rest[ankle].x).sign)
                }
            }
        }
    }
}
