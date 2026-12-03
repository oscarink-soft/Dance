package com.disisot.app.testing

import com.disisot.app.data.lesson.AssetSource
import com.disisot.app.data.lesson.LessonCatalog
import com.disisot.app.data.lesson.LessonNotFoundException
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.domain.model.Lesson
import java.io.File
import java.io.FileNotFoundException

/** Construye el texto de un lesson.json válido; cada parámetro permite romper una regla en una prueba. */
fun lessonJson(
    id: String = "paso-prueba",
    order: Int = 1,
    formatVersion: Int = 1,
    bpm: Int = 120,
    level: String = "beginner",
    frameTimes: List<Long> = listOf(0, 33, 66),
    valuesPerFrame: Int = 132,
    stepCounts: List<Int> = listOf(1, 2, 3, 5, 6, 7),
    title: String = "\"title\":{\"es\":\"Paso de prueba\",\"en\":\"Test step\"}",
    extra: String = "",
): String {
    val frames = frameTimes.joinToString(",") { t ->
        val values = (0 until valuesPerFrame).joinToString(",") { i -> ((i % 4) * 0.1f + t / 10_000f).toString() }
        "{\"t\":$t,\"p\":[$values]}"
    }
    return """
        {
          "formatVersion": $formatVersion,
          "id": "$id",
          "order": $order,
          "style": "salsa",
          "level": "$level",
          $title,
          "description": {"es": "Descripción"},
          "bpm": $bpm,
          "countsPerCycle": 8,
          "stepCounts": ${stepCounts.joinToString(",", "[", "]")},
          "firstCountMs": 0,
          "video": {"file": "video.mp4", "width": 720, "height": 1280, "mirrored": false},
          "source": {"kind": "synthetic"},
          "fps": 30,
          $extra
          "frames": [$frames]
        }
    """.trimIndent()
}

/** Carpetas y archivos en memoria. Clave: ruta completa ("lessons/a/lesson.json"). */
class FakeAssetSource(private val files: Map<String, String>) : AssetSource {
    override fun list(path: String): List<String> =
        files.keys
            .filter { it.startsWith("$path/") }
            .map { it.removePrefix("$path/").substringBefore('/') }
            .distinct()

    override fun readText(path: String): String = files[path] ?: throw FileNotFoundException(path)
}

/** Lee archivos reales del disco (para validar las lecciones incluidas en la app). */
class DirectoryAssetSource(private val root: File) : AssetSource {
    override fun list(path: String): List<String> = File(root, path).list()?.toList().orEmpty()
    override fun readText(path: String): String = File(root, path).readText(Charsets.UTF_8)
}

/** Raíz de los assets de la app, vista desde el directorio del módulo donde corren las pruebas. */
val MAIN_ASSETS = File("src/main/assets")

class FakeLessonRepository(
    var catalogResult: Result<LessonCatalog>,
    private val lessons: Map<String, Lesson> = emptyMap(),
) : LessonRepository {
    var catalogCalls = 0
        private set

    override suspend fun catalog(): LessonCatalog {
        catalogCalls++
        return catalogResult.getOrThrow()
    }

    override suspend fun lesson(id: String): Lesson = lessons[id] ?: throw LessonNotFoundException(id)
}
