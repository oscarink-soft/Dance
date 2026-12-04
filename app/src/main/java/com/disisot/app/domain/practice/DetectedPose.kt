package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseLandmark

/**
 * Pose detectada en un cuadro de la cámara. Las coordenadas están normalizadas respecto a la
 * imagen analizada (ya rotada a la orientación de la pantalla, sin espejar).
 */
data class DetectedPose(
    val landmarks: List<Landmark>,
    val imageWidth: Int,
    val imageHeight: Int,
    val timestampMs: Long,
    val inferenceMs: Long,
) {
    init {
        require(landmarks.size == PoseLandmark.COUNT) { "Se esperaban ${PoseLandmark.COUNT} puntos" }
    }

    operator fun get(landmark: PoseLandmark): Landmark = landmarks[landmark.ordinal]
}

/** Modelos de MediaPipe incluidos en la app. */
enum class PoseModel(val assetPath: String, val label: String) {
    FULL("models/pose_landmarker_full.task", "full"),
    LITE("models/pose_landmarker_lite.task", "lite"),
}

enum class InferenceDelegate { GPU, CPU }
