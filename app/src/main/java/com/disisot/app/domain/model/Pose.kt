package com.disisot.app.domain.model

/**
 * Un punto del cuerpo. [x] e [y] están normalizados a [0, 1] respecto al ancho y alto
 * de la imagen de origen; [z] es la profundidad relativa que entrega MediaPipe
 * (misma escala que x) y [visibility] la confianza de que el punto sea visible.
 */
data class Landmark(
    val x: Float,
    val y: Float,
    val z: Float,
    val visibility: Float,
)

/** Una pose completa (33 puntos) en un instante de la lección. */
data class PoseFrame(
    val timeMs: Long,
    val landmarks: List<Landmark>,
) {
    init {
        require(landmarks.size == PoseLandmark.COUNT) {
            "Una pose debe tener ${PoseLandmark.COUNT} puntos y tiene ${landmarks.size}"
        }
    }

    operator fun get(landmark: PoseLandmark): Landmark = landmarks[landmark.ordinal]
}

/** Partes del cuerpo que la app colorea por separado. */
enum class BodyPart { HEAD, TORSO, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }

/** Un hueso del esqueleto: segmento entre dos puntos, asignado a una parte del cuerpo. */
data class Bone(val from: PoseLandmark, val to: PoseLandmark, val part: BodyPart)

object Skeleton {
    val bones: List<Bone> = listOf(
        Bone(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER, BodyPart.TORSO),
        Bone(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP, BodyPart.TORSO),
        Bone(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_HIP, BodyPart.TORSO),
        Bone(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_HIP, BodyPart.TORSO),
        Bone(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, BodyPart.LEFT_ARM),
        Bone(PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST, BodyPart.LEFT_ARM),
        Bone(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, BodyPart.RIGHT_ARM),
        Bone(PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST, BodyPart.RIGHT_ARM),
        Bone(PoseLandmark.LEFT_HIP, PoseLandmark.LEFT_KNEE, BodyPart.LEFT_LEG),
        Bone(PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE, BodyPart.LEFT_LEG),
        Bone(PoseLandmark.LEFT_ANKLE, PoseLandmark.LEFT_FOOT_INDEX, BodyPart.LEFT_LEG),
        Bone(PoseLandmark.RIGHT_HIP, PoseLandmark.RIGHT_KNEE, BodyPart.RIGHT_LEG),
        Bone(PoseLandmark.RIGHT_KNEE, PoseLandmark.RIGHT_ANKLE, BodyPart.RIGHT_LEG),
        Bone(PoseLandmark.RIGHT_ANKLE, PoseLandmark.RIGHT_FOOT_INDEX, BodyPart.RIGHT_LEG),
    )
}
