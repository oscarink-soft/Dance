package com.disisot.app.domain.scoring

import com.disisot.app.domain.model.Bone
import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.model.PoseLandmark.LEFT_ANKLE
import com.disisot.app.domain.model.PoseLandmark.LEFT_ELBOW
import com.disisot.app.domain.model.PoseLandmark.LEFT_FOOT_INDEX
import com.disisot.app.domain.model.PoseLandmark.LEFT_HIP
import com.disisot.app.domain.model.PoseLandmark.LEFT_KNEE
import com.disisot.app.domain.model.PoseLandmark.LEFT_SHOULDER
import com.disisot.app.domain.model.PoseLandmark.LEFT_WRIST
import com.disisot.app.domain.model.PoseLandmark.RIGHT_ANKLE
import com.disisot.app.domain.model.PoseLandmark.RIGHT_ELBOW
import com.disisot.app.domain.model.PoseLandmark.RIGHT_FOOT_INDEX
import com.disisot.app.domain.model.PoseLandmark.RIGHT_HIP
import com.disisot.app.domain.model.PoseLandmark.RIGHT_KNEE
import com.disisot.app.domain.model.PoseLandmark.RIGHT_SHOULDER
import com.disisot.app.domain.model.PoseLandmark.RIGHT_WRIST
import kotlin.math.atan2

/** Grupos del puntaje final. */
enum class AngleGroup { POSTURE, ARMS }

/**
 * Ángulos del cuerpo que se comparan con el instructor. Cada articulación se mide como el giro
 * de un segmento respecto al anterior (el antebrazo respecto al brazo, el brazo respecto al
 * costado…), así el ángulo no cambia con la distancia a la cámara, con la posición en la imagen
 * ni con el tamaño de la persona. El torso y la línea de hombros se miden respecto a la vertical
 * y la horizontal de la imagen.
 *
 * Los ángulos tienen signo (en 2D, la imagen sin espejar): distinguen un brazo hacia afuera de
 * uno cruzado. Izquierda y derecha son anatómicas, igual en el usuario y en el instructor.
 */
enum class BodyAngle(val group: AngleGroup, vararg points: PoseLandmark) {
    /** Inclinación del torso: de la cadera a los hombros, respecto a la vertical. */
    TORSO_TILT(AngleGroup.POSTURE, LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_HIP, RIGHT_HIP),

    /** Línea de hombros respecto a la horizontal (un hombro caído). */
    SHOULDER_LINE(AngleGroup.POSTURE, LEFT_SHOULDER, RIGHT_SHOULDER),

    /** Brazo respecto al costado (hombro → cadera). */
    LEFT_SHOULDER_ANGLE(AngleGroup.ARMS, LEFT_SHOULDER, LEFT_HIP, LEFT_ELBOW),
    RIGHT_SHOULDER_ANGLE(AngleGroup.ARMS, RIGHT_SHOULDER, RIGHT_HIP, RIGHT_ELBOW),

    /** Antebrazo respecto al brazo. */
    LEFT_ELBOW_ANGLE(AngleGroup.ARMS, LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST),
    RIGHT_ELBOW_ANGLE(AngleGroup.ARMS, RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST),

    /** Muslo respecto al torso. */
    LEFT_HIP_ANGLE(AngleGroup.POSTURE, LEFT_SHOULDER, LEFT_HIP, LEFT_KNEE),
    RIGHT_HIP_ANGLE(AngleGroup.POSTURE, RIGHT_SHOULDER, RIGHT_HIP, RIGHT_KNEE),

    /** Pierna (rodilla → tobillo) respecto al muslo. */
    LEFT_KNEE_ANGLE(AngleGroup.POSTURE, LEFT_HIP, LEFT_KNEE, LEFT_ANKLE),
    RIGHT_KNEE_ANGLE(AngleGroup.POSTURE, RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE),
    ;

    /** Puntos que deben verse para medir este ángulo. */
    val points: List<PoseLandmark> = points.toList()

    companion object {
        val COUNT = entries.size

        private val byBone: Map<Pair<PoseLandmark, PoseLandmark>, BodyAngle> = mapOf(
            (LEFT_SHOULDER to RIGHT_SHOULDER) to SHOULDER_LINE,
            (LEFT_HIP to RIGHT_HIP) to TORSO_TILT,
            (LEFT_SHOULDER to LEFT_HIP) to TORSO_TILT,
            (RIGHT_SHOULDER to RIGHT_HIP) to TORSO_TILT,
            (LEFT_SHOULDER to LEFT_ELBOW) to LEFT_SHOULDER_ANGLE,
            (LEFT_ELBOW to LEFT_WRIST) to LEFT_ELBOW_ANGLE,
            (RIGHT_SHOULDER to RIGHT_ELBOW) to RIGHT_SHOULDER_ANGLE,
            (RIGHT_ELBOW to RIGHT_WRIST) to RIGHT_ELBOW_ANGLE,
            (LEFT_HIP to LEFT_KNEE) to LEFT_HIP_ANGLE,
            (LEFT_KNEE to LEFT_ANKLE) to LEFT_KNEE_ANGLE,
            (LEFT_ANKLE to LEFT_FOOT_INDEX) to LEFT_KNEE_ANGLE,
            (RIGHT_HIP to RIGHT_KNEE) to RIGHT_HIP_ANGLE,
            (RIGHT_KNEE to RIGHT_ANKLE) to RIGHT_KNEE_ANGLE,
            (RIGHT_ANKLE to RIGHT_FOOT_INDEX) to RIGHT_KNEE_ANGLE,
        )

        /** Ángulo que da color a un hueso del esqueleto (el pie sigue a la pierna). */
        fun forBone(bone: Bone): BodyAngle? = byBone[bone.from to bone.to]
    }
}

object JointAngles {
    const val MIN_VISIBILITY = 0.5f

    /**
     * Mide todos los [BodyAngle] de una pose, en grados (−180, 180]. Las coordenadas se pasan a
     * píxeles con [width] × [height] para que los ángulos sean reales aunque la imagen no sea
     * cuadrada. NaN donde algún punto no se ve.
     */
    fun measure(landmarks: List<Landmark>, width: Float, height: Float, minVisibility: Float = MIN_VISIBILITY): FloatArray {
        fun visible(angle: BodyAngle) = angle.points.all { landmarks[it.ordinal].visibility >= minVisibility }
        fun direction(fromX: Float, fromY: Float, toX: Float, toY: Float): Float =
            Math.toDegrees(atan2(((toY - fromY) * height).toDouble(), ((toX - fromX) * width).toDouble())).toFloat()
        fun direction(from: PoseLandmark, to: PoseLandmark): Float {
            val a = landmarks[from.ordinal]
            val b = landmarks[to.ordinal]
            return direction(a.x, a.y, b.x, b.y)
        }
        fun turn(fromA: PoseLandmark, toA: PoseLandmark, fromB: PoseLandmark, toB: PoseLandmark) =
            wrapDegrees(direction(fromB, toB) - direction(fromA, toA))

        return FloatArray(BodyAngle.COUNT) { index ->
            val angle = BodyAngle.entries[index]
            if (!visible(angle)) return@FloatArray Float.NaN
            when (angle) {
                BodyAngle.TORSO_TILT -> {
                    val ls = landmarks[LEFT_SHOULDER.ordinal]
                    val rs = landmarks[RIGHT_SHOULDER.ordinal]
                    val lh = landmarks[LEFT_HIP.ordinal]
                    val rh = landmarks[RIGHT_HIP.ordinal]
                    val up = direction((lh.x + rh.x) / 2f, (lh.y + rh.y) / 2f, (ls.x + rs.x) / 2f, (ls.y + rs.y) / 2f)
                    wrapDegrees(up + 90f) // hacia arriba en la imagen es −90°
                }
                BodyAngle.SHOULDER_LINE -> direction(RIGHT_SHOULDER, LEFT_SHOULDER)
                BodyAngle.LEFT_SHOULDER_ANGLE -> turn(LEFT_SHOULDER, LEFT_HIP, LEFT_SHOULDER, LEFT_ELBOW)
                BodyAngle.RIGHT_SHOULDER_ANGLE -> turn(RIGHT_SHOULDER, RIGHT_HIP, RIGHT_SHOULDER, RIGHT_ELBOW)
                BodyAngle.LEFT_ELBOW_ANGLE -> turn(LEFT_SHOULDER, LEFT_ELBOW, LEFT_ELBOW, LEFT_WRIST)
                BodyAngle.RIGHT_ELBOW_ANGLE -> turn(RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_ELBOW, RIGHT_WRIST)
                BodyAngle.LEFT_HIP_ANGLE -> turn(LEFT_SHOULDER, LEFT_HIP, LEFT_HIP, LEFT_KNEE)
                BodyAngle.RIGHT_HIP_ANGLE -> turn(RIGHT_SHOULDER, RIGHT_HIP, RIGHT_HIP, RIGHT_KNEE)
                BodyAngle.LEFT_KNEE_ANGLE -> turn(LEFT_HIP, LEFT_KNEE, LEFT_KNEE, LEFT_ANKLE)
                BodyAngle.RIGHT_KNEE_ANGLE -> turn(RIGHT_HIP, RIGHT_KNEE, RIGHT_KNEE, RIGHT_ANKLE)
            }
        }
    }
}

/** Lleva un ángulo en grados al rango (−180, 180]. */
fun wrapDegrees(degrees: Float): Float {
    var d = degrees % 360f
    if (d > 180f) d -= 360f
    if (d <= -180f) d += 360f
    return d
}
