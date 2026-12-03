package com.disisot.app.data.lesson

import android.content.res.AssetManager
import com.disisot.app.domain.model.Lesson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** Acceso mínimo a archivos de solo lectura; permite probar el repositorio sin Android. */
interface AssetSource {
    /** Nombres de las entradas dentro de [path] (vacío si no existe). */
    fun list(path: String): List<String>

    /** Contenido de texto del archivo; lanza IOException si no existe. */
    fun readText(path: String): String
}

class AndroidAssetSource(private val assets: AssetManager) : AssetSource {
    override fun list(path: String): List<String> = assets.list(path)?.toList().orEmpty()
    override fun readText(path: String): String =
        assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}

/**
 * Lee las lecciones de assets/lessons/<carpeta>/lesson.json.
 * Para agregar una lección basta con crear una carpeta nueva: no hay índice que mantener.
 */
class AssetLessonRepository(
    private val source: AssetSource,
    private val parser: LessonParser = LessonParser(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LessonRepository {

    private val mutex = Mutex()
    private var cachedCatalog: LessonCatalog? = null
    private val folderById = mutableMapOf<String, String>()
    private val lessonCache = mutableMapOf<String, Lesson>()

    override suspend fun catalog(): LessonCatalog = mutex.withLock {
        cachedCatalog ?: withContext(ioDispatcher) { loadCatalog() }.also { cachedCatalog = it }
    }

    override suspend fun lesson(id: String): Lesson {
        val folder = catalog().let { folderById[id] } ?: throw LessonNotFoundException(id)
        return mutex.withLock {
            lessonCache[id] ?: withContext(ioDispatcher) {
                parser.parseLesson(source.readText(lessonFile(folder)), "$ROOT/$folder")
            }.also { lessonCache[id] = it }
        }
    }

    private fun loadCatalog(): LessonCatalog {
        val problems = mutableListOf<LessonProblem>()
        val summaries = source.list(ROOT).sorted().mapNotNull { folder ->
            try {
                val summary = parser.parseSummary(source.readText(lessonFile(folder)))
                if (folderById.containsKey(summary.id)) {
                    problems += LessonProblem(folder, "el id \"${summary.id}\" está repetido")
                    null
                } else {
                    folderById[summary.id] = folder
                    summary
                }
            } catch (e: LessonFormatException) {
                problems += LessonProblem(folder, e.message.orEmpty())
                null
            } catch (e: IOException) {
                problems += LessonProblem(folder, "falta lesson.json")
                null
            }
        }
        return LessonCatalog(
            lessons = summaries.sortedWith(compareBy({ it.order }, { it.id })),
            problems = problems,
        )
    }

    private fun lessonFile(folder: String) = "$ROOT/$folder/$LESSON_FILE"

    companion object {
        const val ROOT = "lessons"
        const val LESSON_FILE = "lesson.json"
    }
}
