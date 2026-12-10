package com.disisot.app.testing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * Casos compartidos con el sitio (docs/fixtures/coreografia): los mismos archivos prueban el
 * validador y la cuenta de la app y los del sitio, para que nunca den resultados distintos.
 */
object SharedFixtures {
    private val folder = File("../docs/fixtures/coreografia")

    fun read(name: String): JsonObject = Json.parseToJsonElement(File(folder, name).readText()).jsonObject

    /**
     * Copia de [base] con [changes] aplicados: cada clave es una ruta como `song.timing.bpm` o
     * `floor.steps[0].foot`; el valor null quita el campo.
     */
    fun patch(base: JsonObject, changes: JsonObject): JsonObject =
        changes.entries.fold(base) { json, (path, value) -> set(json, parse(path), value) as JsonObject }

    private sealed interface Step
    private data class Key(val name: String) : Step
    private data class Index(val index: Int) : Step

    private fun parse(path: String): List<Step> = path.split('.').flatMap { part ->
        val key = part.substringBefore('[')
        val indexes = Regex("""\[(\d+)]""").findAll(part).map { Index(it.groupValues[1].toInt()) }.toList()
        listOf(Key(key)) + indexes
    }

    private fun set(element: JsonElement?, path: List<Step>, value: JsonElement): JsonElement? {
        val step = path.first()
        val rest = path.drop(1)
        return when (step) {
            is Key -> {
                val obj = element as? JsonObject ?: JsonObject(emptyMap())
                val updated = if (rest.isEmpty()) value else set(obj[step.name], rest, value)
                val map = obj.toMutableMap()
                if (updated == null || updated is JsonNull) map.remove(step.name) else map[step.name] = updated
                JsonObject(map)
            }
            is Index -> {
                val list = (element as JsonArray).toMutableList()
                list[step.index] = if (rest.isEmpty()) value else set(list[step.index], rest, value)!!
                JsonArray(list)
            }
        }
    }
}
