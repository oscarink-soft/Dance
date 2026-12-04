package com.disisot.app.domain.floor

import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.practice.SessionSnapshot
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign

/** Lo que muestra la vista superior en un instante. */
data class FootworkState(
    /** Posición de cada pie; el que va en el aire, a mitad de camino. */
    val feet: FeetPosition,
    /** Pie que lleva el peso del cuerpo. */
    val weight: Foot,
    /** Tiempo de la cuenta en curso (1..N). */
    val count: Int,
    /** Pie que viaja durante este tiempo hacia el siguiente lugar, o null si no se mueve ninguno. */
    val moving: Foot?,
    /** Siguiente paso después del tiempo en curso. */
    val upcoming: FloorStep,
    /** Dónde cae [upcoming]. */
    val upcomingAt: FloorPoint,
)

/** Una huella del mapa: dónde pisa un pie y en qué tiempos (por ejemplo, el 3 y el 6 en el mismo lugar). */
data class FloorMark(val foot: Foot, val at: FloorPoint, val counts: List<Int>)

/** Rectángulo que cubre todas las posiciones de los pies, en cm. */
data class FloorBounds(val minX: Float, val maxX: Float, val minY: Float, val maxY: Float) {
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
}

enum class StepKind {
    /** El pie no se mueve: solo recibe el peso. */
    WEIGHT,

    /** El pie vuelve a su posición inicial. */
    HOME,

    /** El pie va hacia [StepSummary.forward] / [StepSummary.side]. */
    MOVE,
}

/**
 * Un paso dicho con palabras. [forward]: 1 adelante, −1 atrás, 0 ninguno. [side]: 1 hacia la
 * derecha de la persona, −1 hacia su izquierda, 0 ninguno.
 */
data class StepSummary(val count: Int, val foot: Foot, val kind: StepKind, val forward: Int, val side: Int)

/**
 * Recorre un [FloorPlan] en el tiempo.
 *
 * Igual que el instructor de las lecciones, el pie viaja durante el tiempo anterior al suyo y
 * cae justo en su número: el paso del 1 se ve mientras suena el 8. Así la vista superior anticipa
 * lo que viene y coincide con la silueta y el video.
 */
class Footwork(val plan: FloorPlan) {
    private val counts = plan.countsPerCycle
    private val stepByCount: Array<FloorStep?> = arrayOfNulls<FloorStep>(counts).also { array ->
        plan.steps.forEach { array[it.count - 1] = it }
    }

    /** Posición de los pies al caer cada tiempo: índice = tiempo − 1. */
    private val landed: Array<FeetPosition>

    /** Pie con el peso en cada tiempo: índice = tiempo − 1. */
    private val weightAt: Array<Foot>

    init {
        require(plan.steps.isNotEmpty()) { "un plan de pasos necesita al menos un paso" }
        var feet = plan.start
        // Antes del primer paso del ciclo, el peso viene del último paso de la vuelta anterior.
        var weight = plan.steps.last().foot
        val landedList = ArrayList<FeetPosition>(counts)
        val weightList = ArrayList<Foot>(counts)
        for (index in 0 until counts) {
            stepByCount[index]?.let { step ->
                step.to?.let { feet = feet.with(step.foot, it) }
                weight = step.foot
            }
            landedList += feet
            weightList += weight
        }
        landed = landedList.toTypedArray()
        weightAt = weightList.toTypedArray()
    }

    /** Huellas para numerar en el mapa, agrupando los tiempos que caen en el mismo lugar. */
    val marks: List<FloorMark> = plan.steps
        .groupBy { step ->
            val at = landedAt(step)
            Triple(step.foot, (at.x * 2).roundToInt(), (at.y * 2).roundToInt())
        }
        .values
        .map { steps -> FloorMark(steps.first().foot, landedAt(steps.first()), steps.map { it.count }.sorted()) }

    /** Todas las posiciones por las que pasan los pies (centros de las huellas). */
    val bounds: FloorBounds = run {
        val points = landed.flatMap { listOf(it.left, it.right) } + listOf(plan.start.left, plan.start.right)
        FloorBounds(
            minX = points.minOf { it.x },
            maxX = points.maxOf { it.x },
            minY = points.minOf { it.y },
            maxY = points.maxOf { it.y },
        )
    }

    /** Cada paso en palabras, en orden de la cuenta. */
    val summaries: List<StepSummary> = plan.steps.map { step ->
        val before = landed[Math.floorMod(step.count - 2, counts)][step.foot]
        val after = landedAt(step)
        when {
            step.to == null || before.distanceTo(after) < SAME_PLACE_CM ->
                StepSummary(step.count, step.foot, StepKind.WEIGHT, forward = 0, side = 0)
            after.distanceTo(plan.start[step.foot]) < SAME_PLACE_CM ->
                StepSummary(step.count, step.foot, StepKind.HOME, forward = 0, side = 0)
            else -> StepSummary(
                count = step.count,
                foot = step.foot,
                kind = StepKind.MOVE,
                forward = direction(after.y - before.y),
                side = direction(after.x - before.x),
            )
        }
    }

    /**
     * Estado en [beat]: tiempos (con decimales) desde el primer 1; 0 = cae el 1, 1.5 = a mitad
     * del 2. Da la vuelta cada [FloorPlan.countsPerCycle] tiempos y acepta valores negativos.
     */
    fun stateAt(beat: Double): FootworkState {
        val position = beat - floor(beat / counts) * counts
        val index = floor(position).toInt().coerceIn(0, counts - 1)
        val fraction = (position - index).toFloat().coerceIn(0f, 1f)
        val nextIndex = (index + 1) % counts
        val from = landed[index]
        val to = landed[nextIndex]
        val eased = smoothstep(fraction)
        val travelling = stepByCount[nextIndex]?.foot?.takeIf { from[it].distanceTo(to[it]) >= SAME_PLACE_CM }
        val upcoming = (1..counts).firstNotNullOf { offset -> stepByCount[(index + offset) % counts] }
        return FootworkState(
            feet = FeetPosition(from.left.lerp(to.left, eased), from.right.lerp(to.right, eased)),
            weight = weightAt[index],
            count = index + 1,
            moving = travelling,
            upcoming = upcoming,
            upcomingAt = landedAt(upcoming),
        )
    }

    private fun landedAt(step: FloorStep): FloorPoint = landed[step.count - 1][step.foot]

    private fun direction(deltaCm: Float): Int = if (abs(deltaCm) >= DIRECTION_CM) deltaCm.sign.toInt() else 0

    private fun smoothstep(t: Float): Float = t * t * (3 - 2 * t)

    companion object {
        /** Menos de esto entre dos posiciones: el mismo lugar. */
        const val SAME_PLACE_CM = 1f

        /** Desplazamiento mínimo para nombrar una dirección (adelante, a la izquierda…). */
        const val DIRECTION_CM = 4f
    }
}

/** Tiempos (con decimales) transcurridos desde el primer 1, a partir de milisegundos de lección. */
fun beatsSinceFirstCount(elapsedMs: Long, bpm: Int): Double = elapsedMs * bpm / 60_000.0

/**
 * Tiempo de los pasos que corresponde mostrar durante una práctica.
 *
 * - Bailando: el de la sesión.
 * - Esperando, en pausa o al terminar: el inicio del tiempo anterior al punto de arranque. Los pies
 *   quedan en la posición de salida y el siguiente paso marcado es el del 1.
 * - En la entrada (5, 6, 7, 8): quieto en esa misma posición hasta el último tiempo, en el que el
 *   pie empieza a viajar para caer en el 1, como al bailar.
 */
fun SessionSnapshot.footworkBeat(bpm: Int): Double {
    val ready = beatsSinceFirstCount(resumeElapsedMs, bpm) - 1.0
    return when (phase) {
        SessionPhase.DANCING -> beatsSinceFirstCount(elapsedMs, bpm)
        SessionPhase.COUNT_IN -> max(beatsSinceFirstCount(elapsedMs, bpm), ready)
        SessionPhase.WAITING, SessionPhase.PAUSED, SessionPhase.FINISHED -> ready
    }
}
