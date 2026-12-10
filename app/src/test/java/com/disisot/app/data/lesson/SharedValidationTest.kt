package com.disisot.app.data.lesson

import com.disisot.app.testing.SharedFixtures
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import org.junit.Assert.assertTrue
import org.junit.Test

/** El validador de la app con los casos que comparte con el sitio (docs/fixtures/coreografia/validacion.json). */
class SharedValidationTest {

    private val parser = LessonParser()

    @Test
    fun `cumple todos los casos compartidos con el sitio`() {
        val fixtures = SharedFixtures.read("validacion.json")
        val base = fixtures.getValue("base").jsonObject
        val cases = fixtures.getValue("casos").jsonArray
        assertTrue(cases.size >= 30)
        val failures = cases.mapNotNull { element ->
            val case = element.jsonObject
            val name = case.getValue("caso").jsonPrimitive.content
            val json = SharedFixtures.patch(base, case.getValue("cambios").jsonObject).toString()
            val valid = case.getValue("valida").jsonPrimitive.boolean
            val error = runCatching { parser.parseLesson(json, "c") }.exceptionOrNull()
            when {
                valid && error != null -> "$name: debía ser válida y falló con \"${error.message}\""
                !valid && error == null -> "$name: debía fallar y pasó"
                !valid && error !is LessonFormatException -> "$name: falló con ${error!!::class.simpleName}, no con LessonFormatException"
                !valid -> {
                    val mention = case.getValue("menciona").jsonPrimitive.content
                    if (error!!.message.orEmpty().contains(mention)) null else "$name: el mensaje \"${error.message}\" no menciona $mention"
                }
                else -> null
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
