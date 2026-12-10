package com.disisot.app.data.lesson

import com.disisot.app.domain.floor.FeetPosition
import com.disisot.app.domain.floor.FloorPlan
import com.disisot.app.domain.floor.FloorPoint
import com.disisot.app.domain.floor.FloorStep
import com.disisot.app.domain.floor.Foot
import com.disisot.app.domain.model.Instructor
import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.LessonLevel
import com.disisot.app.domain.model.LessonSummary
import com.disisot.app.domain.model.LessonVideo
import com.disisot.app.domain.model.LocalizedText
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import com.disisot.app.domain.rhythm.Clave
import com.disisot.app.domain.rhythm.LessonRhythm
import com.disisot.app.domain.song.LessonSong
import com.disisot.app.domain.song.SongTiming
import com.disisot.app.domain.song.TempoChange
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt

/** El JSON de una lección no cumple el formato. El mensaje explica qué corregir. */
class LessonFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Convierte el texto de lesson.json en modelos de dominio, validando el formato. */
class LessonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun parseSummary(text: String): LessonSummary {
        val dto = decode<LessonSummaryDto>(text)
        checkVersion(dto.formatVersion)
        return toSummary(
            id = dto.id, order = dto.order, style = dto.style, level = dto.level,
            title = dto.title, description = dto.description, bpm = dto.bpm,
            countsPerCycle = dto.countsPerCycle, stepCounts = dto.stepCounts,
        )
    }

    fun parseLesson(text: String, folder: String): Lesson {
        val dto = decode<LessonDto>(text)
        checkVersion(dto.formatVersion)
        val summary = toSummary(
            id = dto.id, order = dto.order, style = dto.style, level = dto.level,
            title = dto.title, description = dto.description, bpm = dto.bpm,
            countsPerCycle = dto.countsPerCycle, stepCounts = dto.stepCounts,
        )
        val instructor = toInstructor(dto)
        if (dto.formatVersion < 2 && instructor == null) {
            fail("video: obligatorio en formatVersion 1; una lección de solo pasos usa formatVersion 2")
        }
        if (dto.formatVersion < 2 && dto.song != null) fail("song: requiere formatVersion 2")
        val floor = dto.floor?.let { toFloorPlan(it, summary.countsPerCycle) }
        if (instructor == null && floor == null) {
            fail("floor: obligatorio en una lección sin instructor (video y frames); es lo único que se practica")
        }
        return Lesson(
            summary = summary,
            folder = folder,
            firstCountMs = dto.firstCountMs,
            instructor = instructor,
            floor = floor,
            rhythm = dto.rhythm?.let(::toRhythm) ?: LessonRhythm.defaultFor(summary.style),
            song = dto.song?.let { toSong(it, summary) },
        )
    }

    /** El video y sus poses van juntos: los dos o ninguno. */
    private fun toInstructor(dto: LessonDto): Instructor? {
        val video = dto.video
        if (video == null) {
            if (dto.frames.isNotEmpty()) fail("frames: sin video no puede haber cuadros; agrega video o quita frames")
            return null
        }
        if (video.file.isBlank()) fail("video.file está vacío")
        if (video.width <= 0 || video.height <= 0) {
            fail("video.width y video.height deben ser mayores que 0")
        }
        if (dto.fps <= 0) fail("fps debe ser mayor que 0")
        if (dto.frames.isEmpty()) fail("la lección no tiene cuadros (frames)")

        val frames = ArrayList<PoseFrame>(dto.frames.size)
        var previousTime = Long.MIN_VALUE
        dto.frames.forEachIndexed { index, frame ->
            if (frame.p.size != VALUES_PER_FRAME) {
                fail("el cuadro $index tiene ${frame.p.size} valores; se esperaban $VALUES_PER_FRAME (33 puntos × 4)")
            }
            if (frame.t <= previousTime) {
                fail("los tiempos deben ser crecientes: el cuadro $index (t=${frame.t}) no avanza")
            }
            previousTime = frame.t
            val landmarks = List(PoseLandmark.COUNT) { i ->
                val base = i * VALUES_PER_LANDMARK
                Landmark(frame.p[base], frame.p[base + 1], frame.p[base + 2], frame.p[base + 3])
            }
            frames += PoseFrame(frame.t, landmarks)
        }
        return Instructor(
            video = LessonVideo(video.file, video.width, video.height, video.mirrored),
            sourceKind = dto.source.kind,
            fps = dto.fps,
            frames = frames,
        )
    }

    /**
     * Mismas reglas que el sitio (web/src/lib/choreography/validate.ts): los casos de
     * docs/fixtures/coreografia/validacion.json se prueban en los dos lados.
     */
    private fun toSong(dto: SongDto, summary: LessonSummary): LessonSong {
        if (!YOUTUBE_ID.matches(dto.youtube)) fail("song.youtube \"${dto.youtube}\" no es un id de video de YouTube (11 caracteres)")
        if (dto.startMs < 0) fail("song.startMs no puede ser negativo")
        if (dto.endMs <= dto.startMs) fail("song.endMs debe ser mayor que song.startMs")
        if (dto.endMs > SONG_MAX_MS) fail("song.endMs pasa de ${SONG_MAX_MS / 3_600_000} horas")
        val timing = dto.timing
        checkSongBpm(timing.bpm, "song.timing.bpm")
        if (timing.firstOneMs !in dto.startMs until dto.endMs) {
            fail("song.timing.firstOneMs debe caer dentro del tramo (song.startMs–song.endMs)")
        }
        if (timing.segments.size > MAX_TEMPO_CHANGES) fail("song.timing.segments admite hasta $MAX_TEMPO_CHANGES cambios")
        var previous = timing.firstOneMs
        timing.segments.forEachIndexed { index, change ->
            val where = "song.timing.segments[$index]"
            if (change.fromMs <= previous) fail("$where.fromMs debe ir después del primer 1 y del cambio anterior")
            if (change.fromMs >= dto.endMs) fail("$where.fromMs debe caer antes de song.endMs")
            checkSongBpm(change.bpm, "$where.bpm")
            previous = change.fromMs
        }
        if (abs(summary.bpm - timing.bpm) >= 1.0) {
            fail("bpm ${summary.bpm} debe ser song.timing.bpm redondeado (${timing.bpm})")
        }
        val songTiming = SongTiming(
            bpm = timing.bpm,
            firstOneMs = timing.firstOneMs,
            segments = timing.segments.map { TempoChange(it.fromMs, it.bpm) },
        )
        // Al menos una vuelta completa de la cuenta entre el primer 1 y el final del tramo.
        if (songTiming.timeOfBeat(summary.countsPerCycle.toDouble()) > dto.endMs) {
            fail("song.endMs: el tramo debe durar al menos una vuelta de la cuenta (${summary.countsPerCycle} tiempos) después del primer 1")
        }
        return LessonSong(dto.youtube, dto.startMs, dto.endMs, songTiming)
    }

    private fun checkSongBpm(bpm: Double, where: String) {
        if (!bpm.isFinite() || bpm < BPM_RANGE.first || bpm > BPM_RANGE.last) {
            fail("$where $bpm fuera de rango (${BPM_RANGE.first}–${BPM_RANGE.last})")
        }
    }

    private fun toRhythm(dto: RhythmDto): LessonRhythm {
        if (dto.pattern !in LessonRhythm.KNOWN_PATTERNS) {
            fail("rhythm.pattern \"${dto.pattern}\" no existe; usa ${LessonRhythm.KNOWN_PATTERNS.joinToString(" o ") { "\"$it\"" }}")
        }
        val clave = Clave.parse(dto.clave) ?: fail("rhythm.clave debe ser \"2-3\" o \"3-2\" (es \"${dto.clave}\")")
        return LessonRhythm(dto.pattern, clave)
    }

    private fun toFloorPlan(dto: FloorDto, countsPerCycle: Int): FloorPlan {
        val start = FeetPosition(
            left = floorPoint(dto.start.left, "floor.start.left"),
            right = floorPoint(dto.start.right, "floor.start.right"),
        )
        if (dto.steps.isEmpty()) fail("floor.steps necesita al menos un paso")
        val steps = dto.steps.mapIndexed { index, step ->
            val where = "floor.steps[$index]"
            if (step.count !in 1..countsPerCycle) fail("$where: count ${step.count} fuera de rango (1–$countsPerCycle)")
            val foot = when (step.foot.lowercase()) {
                "left" -> Foot.LEFT
                "right" -> Foot.RIGHT
                else -> fail("$where: foot \"${step.foot}\" no es válido (left o right)")
            }
            FloorStep(step.count, foot, step.to?.let { floorPoint(it, "$where.to") })
        }.sortedBy { it.count }
        steps.zipWithNext().firstOrNull { (a, b) -> a.count == b.count }?.let { (repeated, _) ->
            fail("floor.steps: el tiempo ${repeated.count} tiene dos pasos")
        }
        // El ciclo se repite: al terminar, cada pie debe estar donde empezó.
        var feet = start
        steps.forEach { step -> step.to?.let { feet = feet.with(step.foot, it) } }
        for (foot in Foot.entries) {
            if (feet[foot].distanceTo(start[foot]) > FLOOR_CLOSE_CM) {
                val name = if (foot == Foot.LEFT) "left" else "right"
                fail(
                    "floor: al terminar la cuenta el pie $name queda en ${format(feet[foot])} y empezó en " +
                        "${format(start[foot])}; debe volver a su lugar para que el paso se repita",
                )
            }
        }
        return FloorPlan(start, steps, countsPerCycle)
    }

    private fun floorPoint(values: List<Float>, where: String): FloorPoint {
        if (values.size != 2) fail("$where debe tener 2 números [x, y] en centímetros")
        if (values.any { it.isNaN() || abs(it) > FLOOR_LIMIT_CM }) fail("$where está fuera de rango (±$FLOOR_LIMIT_CM cm)")
        return FloorPoint(values[0], values[1])
    }

    private fun format(point: FloorPoint) = "[${point.x.roundToInt()}, ${point.y.roundToInt()}]"

    private inline fun <reified T> decode(text: String): T =
        try {
            json.decodeFromString<T>(text)
        } catch (e: SerializationException) {
            throw LessonFormatException("JSON no válido: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw LessonFormatException("JSON no válido: ${e.message}", e)
        }

    private fun checkVersion(version: Int) {
        if (version !in 1..SUPPORTED_FORMAT_VERSION) {
            fail("formatVersion $version no es compatible (esta versión de la app lee hasta $SUPPORTED_FORMAT_VERSION)")
        }
    }

    private fun toSummary(
        id: String,
        order: Int,
        style: String,
        level: String,
        title: Map<String, String>,
        description: Map<String, String>,
        bpm: Int,
        countsPerCycle: Int,
        stepCounts: List<Int>,
    ): LessonSummary {
        if (id.isBlank()) fail("id está vacío")
        if (title.isEmpty()) fail("title necesita al menos un idioma")
        if (bpm !in BPM_RANGE) fail("bpm $bpm fuera de rango (${BPM_RANGE.first}–${BPM_RANGE.last})")
        if (countsPerCycle !in 1..16) fail("countsPerCycle debe estar entre 1 y 16")
        if (stepCounts.any { it !in 1..countsPerCycle }) {
            fail("stepCounts solo puede contener tiempos entre 1 y $countsPerCycle")
        }
        return LessonSummary(
            id = id,
            order = order,
            style = style,
            level = parseLevel(level),
            title = LocalizedText(title),
            description = LocalizedText(description),
            bpm = bpm,
            countsPerCycle = countsPerCycle,
            stepCounts = stepCounts.toSet(),
        )
    }

    private fun parseLevel(value: String): LessonLevel = when (value.lowercase()) {
        "beginner" -> LessonLevel.BEGINNER
        "intermediate" -> LessonLevel.INTERMEDIATE
        "advanced" -> LessonLevel.ADVANCED
        else -> fail("level \"$value\" no es válido (beginner, intermediate o advanced)")
    }

    private fun fail(message: String): Nothing = throw LessonFormatException(message)

    companion object {
        /** 2: instructor opcional (lecciones de solo pasos) y canción de YouTube. */
        const val SUPPORTED_FORMAT_VERSION = 2
        const val VALUES_PER_LANDMARK = 4
        const val VALUES_PER_FRAME = PoseLandmark.COUNT * VALUES_PER_LANDMARK
        val BPM_RANGE = 40..240

        /** Máximo alejamiento de una huella respecto al centro, en cm. */
        const val FLOOR_LIMIT_CM = 300

        /** Tolerancia para considerar que un pie volvió a su lugar, en cm. */
        const val FLOOR_CLOSE_CM = 1f

        /** Id de un video de YouTube: 11 letras, números, "-" o "_". */
        private val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{11}$")

        /** Tope del tramo de una canción: 3 horas. */
        const val SONG_MAX_MS = 3L * 60 * 60 * 1000

        const val MAX_TEMPO_CHANGES = 64
    }
}
