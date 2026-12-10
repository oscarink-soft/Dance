package com.disisot.app.domain.floor

import com.disisot.app.domain.model.Instructor
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.practice.torsoLength
import kotlin.math.abs

/**
 * Dónde cae el piso de la vista superior en el video del instructor (vista de frente), para
 * dibujar la cuadrícula del piso en perspectiva bajo sus pies.
 *
 * Una cámara a la altura de la cintura ve el piso aplastado: un paso hacia la cámara baja el pie
 * en la imagen mucho menos de lo que lo movería de lado. [project] sigue el modelo de una cámara
 * nivelada: lo que está más cerca se ve más grande y más abajo.
 *
 * - [originX], [originY]: píxel del video donde cae el punto (0, 0) del piso, entre los pies en
 *   la posición de salida.
 * - [pxPerCmX]: píxeles por centímetro a lo ancho a esa distancia; negativo si la derecha de la
 *   persona queda a la izquierda de la imagen (lo normal: mira a la cámara).
 * - [pxPerCmY]: píxeles que baja la imagen por cada centímetro que el pie se acerca a la cámara.
 * - [depthCm]: distancia de la cámara a la persona, para la perspectiva.
 */
data class FloorProjection(
    val originX: Float,
    val originY: Float,
    val pxPerCmX: Float,
    val pxPerCmY: Float,
    val depthCm: Float,
) {
    /** Píxel del video (x, y) donde se ve el punto del piso [x], [y] (cm). Escribe en [out]. */
    fun project(x: Float, y: Float, out: FloatArray) {
        // Más allá de la cámara no hay piso que dibujar.
        val closer = minOf(y, depthCm * MAX_APPROACH)
        val perspective = depthCm / (depthCm - closer)
        out[0] = originX + pxPerCmX * x * perspective
        out[1] = originY + pxPerCmY * closer * perspective
    }

    companion object {
        /** Altura típica de la cámara del instructor (teléfono apoyado a la altura de la cadera). */
        const val CAMERA_HEIGHT_CM = 100f

        /** Sin pasos adelante o atrás para medirlo: el piso se aplasta así (cámara a ~1 m de altura y ~3 m). */
        const val DEFAULT_FLATTENING = 0.33f

        /** Largo de torso (hombros a cadera) de una persona adulta, para la escala si no hay otra. */
        const val TORSO_CM = 50f
        private const val MAX_APPROACH = 0.7f
        private const val MIN_SPREAD_CM2 = 16f

        /**
         * Mide el piso en el video comparando dónde pisa cada pie (en [Footwork], cm) con dónde
         * se ve el pie en las poses de la lección: el punto medio entre talón y punta.
         */
        fun fit(lesson: Lesson, instructor: Instructor, footwork: Footwork): FloorProjection {
            val w = instructor.video.width.toFloat()
            val h = instructor.video.height.toFloat()
            val floorX = ArrayList<Float>()
            val floorY = ArrayList<Float>()
            val imageX = ArrayList<Float>()
            val imageY = ArrayList<Float>()
            val counts = footwork.plan.countsPerCycle
            val beatMs = lesson.summary.beatMs
            for (index in 0 until counts) {
                // Justo al caer el tiempo: los pies están quietos donde dice el plan.
                val beat = index + SETTLED_BEAT
                val state = footwork.stateAt(beat)
                val frame = instructor.frameAt(lesson.firstCountMs + (beat * beatMs).toLong())
                for (foot in Foot.entries) {
                    if (foot == state.moving) continue
                    val (heel, toe) = if (foot == Foot.LEFT) {
                        PoseLandmark.LEFT_HEEL to PoseLandmark.LEFT_FOOT_INDEX
                    } else {
                        PoseLandmark.RIGHT_HEEL to PoseLandmark.RIGHT_FOOT_INDEX
                    }
                    val point = state.feet[foot]
                    floorX += point.x
                    floorY += point.y
                    imageX += (frame[heel].x + frame[toe].x) / 2f * w
                    imageY += (frame[heel].y + frame[toe].y) / 2f * h
                }
            }
            val torso = instructor.frames.map { torsoLength(it.landmarks, w, h) }.sorted().let { it[it.size / 2] }
            val fallbackScale = torso / TORSO_CM

            val lateral = Line.fit(floorX, imageX)
            val pxPerCmX = lateral?.slope?.takeIf { abs(it) in fallbackScale * 0.4f..fallbackScale * 2.5f } ?: -fallbackScale
            val originX = lateral?.takeIf { it.slope == pxPerCmX }?.intercept ?: (imageX.average().toFloat() - pxPerCmX * floorX.average().toFloat())

            val depth = Line.fit(floorY, imageY)
            val flattening = depth?.slope?.div(abs(pxPerCmX))?.takeIf { it in 0.08f..1f }
            val pxPerCmY = abs(pxPerCmX) * (flattening ?: DEFAULT_FLATTENING)
            val originY = depth?.takeIf { flattening != null }?.intercept ?: (imageY.average().toFloat() - pxPerCmY * floorY.average().toFloat())

            return FloorProjection(
                originX = originX,
                originY = originY,
                pxPerCmX = pxPerCmX,
                pxPerCmY = pxPerCmY,
                depthCm = (CAMERA_HEIGHT_CM / (flattening ?: DEFAULT_FLATTENING)).coerceIn(150f, 800f),
            )
        }

        /** Un poco después de caer el tiempo, para no tomar el cuadro justo en el que el pie llega. */
        private const val SETTLED_BEAT = 0.1

        private class Line(val slope: Float, val intercept: Float) {
            companion object {
                /** Recta de mínimos cuadrados; null si los puntos casi no varían en [x]. */
                fun fit(x: List<Float>, y: List<Float>): Line? {
                    if (x.size < 2) return null
                    val mx = x.average()
                    val my = y.average()
                    var sxx = 0.0
                    var sxy = 0.0
                    for (i in x.indices) {
                        sxx += (x[i] - mx) * (x[i] - mx)
                        sxy += (x[i] - mx) * (y[i] - my)
                    }
                    if (sxx / x.size < MIN_SPREAD_CM2) return null
                    val slope = sxy / sxx
                    return Line(slope.toFloat(), (my - slope * mx).toFloat())
                }
            }
        }
    }
}

/** La cuadrícula del piso de una lección y dónde cae en su video, para dibujarla de frente. */
class FloorPerspective(val grid: FloorGrid, val projection: FloorProjection) {
    companion object {
        /** null si la lección no trae instructor: no hay video donde dibujar el piso. */
        fun of(lesson: Lesson, footwork: Footwork): FloorPerspective? {
            val instructor = lesson.instructor ?: return null
            return FloorPerspective(FloorGrid.of(footwork), FloorProjection.fit(lesson, instructor, footwork))
        }
    }
}
