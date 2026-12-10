package com.disisot.app.data.lesson

import kotlinx.serialization.Serializable

/*
 * Formato en disco de una lección (lesson.json). Documentado en docs/formato-leccion.md.
 * Los DTO reflejan el JSON tal cual; LessonParser los valida y convierte al modelo de dominio.
 */

/** Solo los metadatos: al decodificar con ignoreUnknownKeys, la lista de poses se salta. */
@Serializable
internal data class LessonSummaryDto(
    val formatVersion: Int,
    val id: String,
    val order: Int = Int.MAX_VALUE,
    val style: String,
    val level: String = "beginner",
    val title: Map<String, String>,
    val description: Map<String, String> = emptyMap(),
    val bpm: Int,
    val countsPerCycle: Int = 8,
    val stepCounts: List<Int> = listOf(1, 2, 3, 5, 6, 7),
)

@Serializable
internal data class LessonDto(
    val formatVersion: Int,
    val id: String,
    val order: Int = Int.MAX_VALUE,
    val style: String,
    val level: String = "beginner",
    val title: Map<String, String>,
    val description: Map<String, String> = emptyMap(),
    val bpm: Int,
    val countsPerCycle: Int = 8,
    val stepCounts: List<Int> = listOf(1, 2, 3, 5, 6, 7),
    val firstCountMs: Long = 0,
    /** Video del instructor; junto con [frames], opcional desde formatVersion 2 ("solo pasos"). */
    val video: VideoDto? = null,
    val source: SourceDto = SourceDto(),
    val fps: Int = 30,
    val frames: List<FrameDto> = emptyList(),
    val floor: FloorDto? = null,
    val rhythm: RhythmDto? = null,
    /** Canción de YouTube con el tiempo marcado (formatVersion 2). */
    val song: SongDto? = null,
)

/** Canción de YouTube: id del video, tramo que se baila (ms del video) y el tiempo marcado. */
@Serializable
internal data class SongDto(
    val youtube: String,
    val startMs: Long = 0,
    val endMs: Long,
    val timing: SongTimingDto,
)

@Serializable
internal data class SongTimingDto(
    val bpm: Double,
    val firstOneMs: Long,
    val segments: List<TempoChangeDto> = emptyList(),
)

/** Desde [fromMs] la canción va a [bpm]. */
@Serializable
internal data class TempoChangeDto(val fromMs: Long, val bpm: Double)

/** Ritmo que toca la app (opcional). Sin él: salsa 2-3 si el estilo es salsa; si no, una campana en cada tiempo. */
@Serializable
internal data class RhythmDto(val pattern: String, val clave: String = "2-3")

@Serializable
internal data class VideoDto(
    val file: String,
    val width: Int,
    val height: Int,
    val mirrored: Boolean = false,
)

@Serializable
internal data class SourceDto(val kind: String = "unknown")

/** Un cuadro: tiempo en ms y 33 puntos aplanados como [x, y, z, visibilidad, …] (132 valores). */
@Serializable
internal data class FrameDto(val t: Long, val p: List<Float>)

/** Pasos vistos desde arriba (opcional). Posiciones como [x, y] en cm: x a la derecha de la persona, y hacia adelante. */
@Serializable
internal data class FloorDto(val start: FloorStartDto, val steps: List<FloorStepDto>)

@Serializable
internal data class FloorStartDto(val left: List<Float>, val right: List<Float>)

/** Sin [to], el pie no se mueve: solo cambia el peso. */
@Serializable
internal data class FloorStepDto(val count: Int, val foot: String, val to: List<Float>? = null)
