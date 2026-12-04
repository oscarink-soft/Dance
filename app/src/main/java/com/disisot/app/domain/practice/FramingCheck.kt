package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.PoseLandmark

/** Resultado del control de encuadre, de más grave a correcto. */
enum class FramingStatus {
    /** No hay una persona clara frente a la cámara. */
    NO_PERSON,

    /** Falta la cabeza o los pies: hay que alejarse (2 a 3 m). */
    MOVE_BACK,

    /** El cuerpo se sale por un lado: hay que moverse al centro. */
    MOVE_TO_CENTER,

    /** El cuerpo se ve muy pequeño: hay que acercarse. */
    MOVE_CLOSER,

    /** Cuerpo completo dentro del encuadre. */
    OK,
}

/**
 * Comprueba si el cuerpo entra completo en la parte VISIBLE de la imagen (después del recorte
 * de pantalla). Usa la nariz como referencia de la cabeza y los tobillos para los pies.
 */
class FramingCheck(
    private val minVisibility: Float = 0.5f,
    /** Margen interior, en fracción de la zona visible, que se exige alrededor del cuerpo. */
    private val margin: Float = 0.02f,
    /** Altura mínima del cuerpo (nariz a tobillos) como fracción de la altura visible. */
    private val minBodyHeight: Float = 0.40f,
) {

    fun evaluate(landmarks: List<Landmark>?, visible: NormalizedRect = NormalizedRect.FULL): FramingStatus {
        if (landmarks == null || landmarks.size != PoseLandmark.COUNT) return FramingStatus.NO_PERSON
        fun lm(p: PoseLandmark) = landmarks[p.ordinal]

        val torso = listOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER, PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)
        if (torso.map { lm(it).visibility }.average() < minVisibility) return FramingStatus.NO_PERSON

        val mx = margin * visible.width
        val my = margin * visible.height
        fun insideVertically(l: Landmark) = l.visibility >= minVisibility && l.y >= visible.top + my && l.y <= visible.bottom - my
        fun insideHorizontally(l: Landmark) = l.x >= visible.left + mx && l.x <= visible.right - mx

        val head = lm(PoseLandmark.NOSE)
        val feet = listOf(lm(PoseLandmark.LEFT_ANKLE), lm(PoseLandmark.RIGHT_ANKLE))
        if (!insideVertically(head) || feet.any { !insideVertically(it) }) return FramingStatus.MOVE_BACK

        val sides = torso.map(::lm) + head + feet
        if (sides.any { !insideHorizontally(it) }) return FramingStatus.MOVE_TO_CENTER

        val bodyHeight = (feet.maxOf { it.y } - head.y) / visible.height
        if (bodyHeight < minBodyHeight) return FramingStatus.MOVE_CLOSER

        return FramingStatus.OK
    }
}

/**
 * Evita que un aviso parpadee: un valor nuevo solo se publica si se mantiene [holdMs].
 */
class StableValue<T>(initial: T, private val holdMs: Long = 600L) {
    var value: T = initial
        private set
    private var candidate: T = initial
    private var candidateSinceMs = 0L

    fun update(newValue: T, nowMs: Long): T {
        if (newValue == value) {
            candidate = newValue
            return value
        }
        if (newValue != candidate) {
            candidate = newValue
            candidateSinceMs = nowMs
        }
        if (nowMs - candidateSinceMs >= holdMs) value = newValue
        return value
    }
}
