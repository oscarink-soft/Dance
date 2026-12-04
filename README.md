# Dance

App Android para aprender a bailar frente a la cámara frontal, usada como el espejo de una academia. Te ves a ti mismo en pantalla, con la silueta del instructor encima, y la app compara tu pose con la suya.

- Paquete: `com.disisot.app`
- Kotlin, Jetpack Compose, MVVM, Gradle con Kotlin DSL
- Funciona sin conexión. La detección de pose (MediaPipe) corre en el teléfono.
- minSdk 26 · targetSdk 37 · compileSdk 37.2

## Estado

| Fase | Contenido | Estado |
|---|---|---|
| 1 | Estructura, tema, navegación y lista de lecciones con datos de ejemplo | Aprobada |
| 2 | Cámara frontal espejada, detección de pose y esqueleto del usuario | Pendiente |
| 3 | Silueta guía sincronizada, velocidad, bucle y conteo | Pendiente |
| 4 | Comparación de poses, colores por segmento y puntaje | Pendiente |
| 5 | Script de extracción de poses desde video | Pendiente |

Capturas de la Fase 1 (generadas con Roborazzi; todas en [`docs/screenshots/fase-1/`](docs/screenshots/fase-1/)):

<p>
  <img src="docs/screenshots/fase-1/01-lista-claro.png" width="220" alt="Lista de lecciones, tema claro">
  <img src="docs/screenshots/fase-1/03-detalle-claro.png" width="220" alt="Detalle de lección, tema claro">
  <img src="docs/screenshots/fase-1/05-detalle-oscuro.png" width="220" alt="Detalle de lección, tema oscuro">
</p>
<img src="docs/screenshots/fase-1/06-lista-tv-claro.png" width="668" alt="Lista de lecciones en televisor">

## Requisitos

- JDK 17 o superior (probado con 21)
- Android SDK con la plataforma **Android 17 (API 37.2)**. Compose 1.13 la exige para compilar.
- Opcional, para generar lecciones: Python 3.10+, Pillow y ffmpeg

Con Android Studio, abre la carpeta del proyecto y él descarga lo que falte. Desde la terminal, crea `local.properties` con la ruta del SDK:

```properties
sdk.dir=/ruta/a/Android/sdk
```

## Compilar

```bash
./gradlew assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

## Instalar en un teléfono

1. En el teléfono, activa las **Opciones de desarrollador**: en *Ajustes → Acerca del teléfono*, toca siete veces *Número de compilación*.
2. En *Opciones de desarrollador*, activa **Depuración por USB**.
3. Conecta el teléfono por USB y acepta la huella de la computadora.
4. Instala:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O, desde Android Studio, elige el dispositivo y pulsa *Run*.

Para ver la app en el televisor, usa la función de transmitir pantalla del teléfono (Smart View, Chromecast, etc.). La interfaz está pensada para leerse a distancia, tanto en horizontal como en vertical.

## Pruebas

```bash
./gradlew testDebugUnitTest
```

Corre las pruebas unitarias (lectura del JSON, repositorio de lecciones, tiempos de la cuenta, ViewModels) y dibuja todas las pantallas con Robolectric para detectar fallos.

Para regenerar las capturas de pantalla en `docs/screenshots/fase-1/`:

```bash
./gradlew recordRoborazziDebug
```

## Agregar una lección nueva

Cada lección es una carpeta dentro de `app/src/main/assets/lessons/`:

```
app/src/main/assets/lessons/
└── salsa-cross-body/        ← nombre libre; se recomienda igual al id
    ├── lesson.json          ← metadatos + secuencia de poses del instructor
    └── video.mp4            ← video de referencia
```

1. Crea la carpeta y copia dentro `lesson.json` y el video.
2. Revisa que el `id` no se repita y ajusta `order` para ubicarla en la lista.
3. Compila e instala. La app busca las carpetas sola: no hay índice que mantener.

Si una lección tiene errores de formato, la app la omite y muestra al final de la lista qué carpeta falló y por qué.

El formato completo está en [`docs/formato-leccion.md`](docs/formato-leccion.md).

### Generar el JSON desde un video

En la Fase 5 se agrega `tools/pose_extractor/`: un script de Python con MediaPipe que recibe el video de un instructor y genera `lesson.json`.

### Lecciones de ejemplo (sintéticas)

Las dos lecciones incluidas las genera un script, sin usar video real:

```bash
pip install pillow           # y ffmpeg instalado en el sistema
python3 tools/synthetic/generate_synthetic_lessons.py
```

El script reescribe `assets/lessons/salsa-basico-adelante-atras` y `assets/lessons/salsa-basico-lateral`. Con `--no-video` genera solo los JSON.

## Estructura

```
app/src/main/java/com/disisot/app/
├── DanceApp.kt, MainActivity.kt, AppContainer.kt   (inyección de dependencias manual)
├── domain/model/        Lesson, PoseFrame, Landmark, PoseLandmark (33 puntos), Skeleton
├── data/lesson/         DTO del JSON, LessonParser (valida), AssetLessonRepository
├── data/settings/       Preferencia de tema (DataStore)
└── ui/
    ├── theme/           Paleta "Mango y Caribe", tipografía, espaciado
    ├── components/      CountBar (barra de 8 tiempos), PoseFigure, botones
    ├── navigation/      Navigation 3
    ├── lessons/         Lista de lecciones
    ├── lessondetail/    Detalle con vista previa animada del instructor
    ├── practice/        Modo espejo (Fase 2)
    └── settings/        Tema claro / oscuro
tools/synthetic/         Generador de lecciones de ejemplo
docs/                    Formato de lección y capturas
```

## Diseño

- Tema claro como principal y oscuro como segunda opción, en *Ajustes*. La app no sigue el tema del sistema: lo eliges tú.
- Paleta "Mango y Caribe": naranja mango `#F07A1E` (con texto oscuro), naranja para texto `#B54708`, verde azulado `#0B6E69` y fondo `#FFF8EF`.
- Tipografías incluidas en la app, porque funciona sin conexión: **Bricolage Grotesque** para títulos y números, **Instrument Sans** para la interfaz. Ambas con licencia SIL OFL 1.1; ver `third_party/fonts/`.
- Todos los textos están en `res/values/strings.xml`, listos para traducir. Los títulos y descripciones de las lecciones se traducen dentro del propio JSON.

## Versiones

Las versiones de las librerías están en `gradle/libs.versions.toml`. Se tomaron de la documentación oficial en diciembre de 2026:

- AGP 9.5.3 y Gradle 9.9.3
- Kotlin 2.5.0
- Compose BOM 2026.12.00
- Navigation 3 1.2.2
- Lifecycle 2.11.1
- DataStore 1.3.0
- kotlinx-serialization 1.13.0
- Robolectric 4.18.1 y Roborazzi 1.81.0
