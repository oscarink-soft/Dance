package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseLandmark

/**
 * Persona de pie, de frente, en coordenadas normalizadas de la imagen. [top] es la altura de la
 * nariz y [bottom] la de los tobillos; [centerX] el centro del cuerpo.
 */
internal fun standingPose(
    centerX: Float = 0.5f,
    top: Float = 0.15f,
    bottom: Float = 0.85f,
    visibility: Float = 0.95f,
): List<Landmark> {
    val h = bottom - top
    fun at(dx: Float, fy: Float) = Landmark(centerX + dx * h, top + fy * h, 0f, visibility)
    val points = HashMap<PoseLandmark, Landmark>()
    PoseLandmark.entries.forEach { points[it] = at(0f, 0f) }
    points[PoseLandmark.NOSE] = at(0f, 0f)
    // Lado izquierdo de la persona = mayor x en la imagen.
    points[PoseLandmark.LEFT_EAR] = at(0.04f, -0.01f)
    points[PoseLandmark.RIGHT_EAR] = at(-0.04f, -0.01f)
    points[PoseLandmark.LEFT_SHOULDER] = at(0.11f, 0.16f)
    points[PoseLandmark.RIGHT_SHOULDER] = at(-0.11f, 0.16f)
    points[PoseLandmark.LEFT_ELBOW] = at(0.15f, 0.34f)
    points[PoseLandmark.RIGHT_ELBOW] = at(-0.15f, 0.34f)
    points[PoseLandmark.LEFT_WRIST] = at(0.16f, 0.50f)
    points[PoseLandmark.RIGHT_WRIST] = at(-0.16f, 0.50f)
    points[PoseLandmark.LEFT_HIP] = at(0.07f, 0.52f)
    points[PoseLandmark.RIGHT_HIP] = at(-0.07f, 0.52f)
    points[PoseLandmark.LEFT_KNEE] = at(0.07f, 0.76f)
    points[PoseLandmark.RIGHT_KNEE] = at(-0.07f, 0.76f)
    points[PoseLandmark.LEFT_ANKLE] = at(0.07f, 1f)
    points[PoseLandmark.RIGHT_ANKLE] = at(-0.07f, 1f)
    return PoseLandmark.entries.map { points.getValue(it) }
}

internal fun List<Landmark>.with(landmark: PoseLandmark, transform: (Landmark) -> Landmark): List<Landmark> =
    mapIndexed { index, l -> if (index == landmark.ordinal) transform(l) else l }
