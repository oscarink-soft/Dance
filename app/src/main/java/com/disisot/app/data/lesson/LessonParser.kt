package com.disisot.app.data.lesson

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.Lesson
import com.disisot.app.domain.model.LessonLevel
import com.disisot.app.domain.model.LessonSummary
import com.disisot.app.domain.model.LessonVideo
import com.disisot.app.domain.model.LocalizedText
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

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
        if (dto.video.file.isBlank()) fail("video.file está vacío")
        if (dto.video.width <= 0 || dto.video.height <= 0) {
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

        return Lesson(
            summary = summary,
            folder = folder,
            firstCountMs = dto.firstCountMs,
            video = LessonVideo(dto.video.file, dto.video.width, dto.video.height, dto.video.mirrored),
            sourceKind = dto.source.kind,
            fps = dto.fps,
            frames = frames,
        )
    }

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
        const val SUPPORTED_FORMAT_VERSION = 1
        const val VALUES_PER_LANDMARK = 4
        const val VALUES_PER_FRAME = PoseLandmark.COUNT * VALUES_PER_LANDMARK
        val BPM_RANGE = 40..240
    }
}
