// Archivo raíz: solo declara los plugins; cada módulo los aplica.
plugins {
    alias(libs.plugins.android.application) apply false
    // Fija la versión de Kotlin (AGP 9 trae Kotlin integrado, pero con una versión anterior).
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
}
