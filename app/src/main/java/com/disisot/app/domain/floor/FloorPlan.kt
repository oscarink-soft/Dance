package com.disisot.app.domain.floor

/** Pie del bailarín (izquierdo y derecho de la persona). */
enum class Foot { LEFT, RIGHT }

/**
 * Punto del piso visto desde arriba, en centímetros. [x] crece hacia la derecha de la persona y
 * [y] hacia adelante, es decir, hacia la pantalla (o la cámara del instructor).
 */
data class FloorPoint(val x: Float, val y: Float) {
    fun lerp(to: FloorPoint, t: Float): FloorPoint = FloorPoint(x + (to.x - x) * t, y + (to.y - y) * t)

    fun distanceTo(other: FloorPoint): Float = kotlin.math.hypot(other.x - x, other.y - y)
}

/** Dónde está cada pie. */
data class FeetPosition(val left: FloorPoint, val right: FloorPoint) {
    operator fun get(foot: Foot): FloorPoint = if (foot == Foot.LEFT) left else right

    fun with(foot: Foot, point: FloorPoint): FeetPosition =
        if (foot == Foot.LEFT) copy(left = point) else copy(right = point)
}

/**
 * Un paso: en el tiempo [count] el pie [foot] llega a [to] y recibe el peso del cuerpo. Si [to]
 * es null, el pie no se mueve: solo cambia el peso (como el 2 y el 6 del básico).
 */
data class FloorStep(val count: Int, val foot: Foot, val to: FloorPoint?)

/**
 * Los pasos de la lección vistos desde arriba: la posición inicial de los pies y qué pie se mueve
 * en cada tiempo. El parser garantiza que [steps] va ordenado, sin tiempos repetidos, y que al
 * terminar el ciclo los pies vuelven a [start] (así el bucle no salta).
 */
data class FloorPlan(
    val start: FeetPosition,
    val steps: List<FloorStep>,
    val countsPerCycle: Int,
)
