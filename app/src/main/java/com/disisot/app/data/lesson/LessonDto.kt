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
    val video: VideoDto,
    val source: SourceDto = SourceDto(),
    val fps: Int = 30,
    val frames: List<FrameDto>,
)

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
