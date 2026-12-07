# Formato de lección (`lesson.json`, versión 1)

Cada lección vive en `app/src/main/assets/lessons/<carpeta>/` y tiene dos archivos:

- `lesson.json`: metadatos y la secuencia de poses del instructor.
- El video de referencia, con el nombre que indique `video.file`.

## Ejemplo

```json
{
  "formatVersion": 1,
  "id": "salsa-basico-adelante-atras",
  "order": 1,
  "style": "salsa",
  "level": "beginner",
  "title": { "es": "Básico adelante y atrás", "en": "Forward and back basic" },
  "description": { "es": "El paso base de la salsa en línea…" },
  "bpm": 100,
  "countsPerCycle": 8,
  "stepCounts": [1, 2, 3, 5, 6, 7],
  "rhythm": { "pattern": "salsa", "clave": "2-3" },
  "firstCountMs": 0,
  "video": { "file": "video.mp4", "width": 720, "height": 1280, "mirrored": false },
  "source": { "kind": "synthetic" },
  "fps": 30,
  "frames": [
    { "t": 0,  "p": [0.5092, 0.1992, -0.32, 0.95, …] },
    { "t": 33, "p": [ … ] }
  ]
}
```

## Campos

| Campo | Obligatorio | Descripción |
|---|---|---|
| `formatVersion` | sí | Versión del formato. La app lee la `1`. |
| `id` | sí | Identificador único, sin espacios (`salsa-basico-lateral`). |
| `order` | no | Posición en la lista; menor va primero. |
| `style` | sí | Estilo de baile (`salsa`). |
| `level` | no | `beginner`, `intermediate` o `advanced`. Por defecto `beginner`. |
| `title` | sí | Título por idioma. Si falta el idioma del teléfono, se usa `es`. |
| `description` | no | Descripción por idioma. |
| `bpm` | sí | Tiempos por minuto a velocidad 1x (40–240). |
| `countsPerCycle` | no | Tiempos de la cuenta (por defecto 8). |
| `stepCounts` | no | Tiempos en los que se da un paso; los demás son pausas. Por defecto `[1,2,3,5,6,7]`. |
| `rhythm` | no | Música que la app toca durante la práctica (ver abajo). Por defecto, salsa con clave 2-3 si `style` es `salsa`, y si no, una campana en cada tiempo. |
| `firstCountMs` | no | Milisegundo del video en el que suena el tiempo 1. |
| `video.file` | sí | Nombre del video dentro de la carpeta. |
| `video.width`, `video.height` | sí | Tamaño del video en píxeles. Hacen falta para calcular ángulos reales a partir de coordenadas normalizadas. |
| `video.mirrored` | no | `true` si el video ya viene espejado. |
| `source.kind` | no | `synthetic` (generado) o `mediapipe` (extraído de video con `tools/pose_extractor`). La app no lo usa; las lecciones extraídas agregan `source.model` (modelo usado) y `source.cycleStartMs` (dónde empezaba la vuelta en el video original). |
| `fps` | no | Cuadros por segundo de la secuencia. |
| `frames` | sí | Lista de cuadros, con `t` estrictamente creciente. |
| `floor` | no | Pasos vistos desde arriba (ver abajo). Sin este campo, la lección no muestra la vista superior. |

## Cada cuadro

- `t`: tiempo en milisegundos desde el inicio del video.
- `p`: 132 números, es decir, 33 puntos × `[x, y, z, visibilidad]`, en el orden de MediaPipe Pose Landmarker:

| # | Punto | # | Punto | # | Punto |
|---|---|---|---|---|---|
| 0 | nariz | 11 | hombro izq. | 23 | cadera izq. |
| 1–3 | ojo izq. (int., centro, ext.) | 12 | hombro der. | 24 | cadera der. |
| 4–6 | ojo der. (int., centro, ext.) | 13 / 14 | codo izq. / der. | 25 / 26 | rodilla izq. / der. |
| 7 / 8 | oreja izq. / der. | 15 / 16 | muñeca izq. / der. | 27 / 28 | tobillo izq. / der. |
| 9 / 10 | boca izq. / der. | 17–22 | meñique, índice y pulgar | 29–32 | talón y punta del pie |

Convenciones:

- **x, y** están normalizados a [0, 1] respecto al ancho y alto del video; y crece hacia abajo.
- **z** es la profundidad relativa de MediaPipe (negativa = más cerca de la cámara).
- En lecciones extraídas de video, un punto que queda fuera de la imagen (por ejemplo, un pie cortado) puede tener x o y fuera de [0, 1]: MediaPipe estima dónde estaría. Su visibilidad es baja.
- **Izquierda y derecha son las de la persona.** Si el instructor mira a la cámara, su lado izquierdo aparece a la derecha de la imagen.
- **Las coordenadas nunca van espejadas.** La app espeja al dibujar, en modo espejo.

## Pasos vistos desde arriba (`floor`)

La vista de frente casi no deja ver si un pie va hacia adelante o hacia atrás. Por eso cada lección puede traer un mapa del piso, que la app dibuja en el detalle de la lección y en un recuadro durante la práctica.

```json
"floor": {
  "start": { "left": [-8, 0], "right": [8, 0] },
  "steps": [
    { "count": 1, "foot": "left", "to": [-8, 16] },
    { "count": 2, "foot": "right" },
    { "count": 3, "foot": "left", "to": [-8, 0] },
    { "count": 5, "foot": "right", "to": [8, -16] },
    { "count": 6, "foot": "left" },
    { "count": 7, "foot": "right", "to": [8, 0] }
  ]
}
```

- Las posiciones son `[x, y]` en **centímetros**, del centro de cada pie: **x** crece hacia la **derecha de la persona** e **y** hacia **adelante**, es decir, hacia la cámara.
- `start`: dónde están los pies antes del primer paso.
- `steps`: en el tiempo `count`, el pie `foot` (`left` o `right`) llega a `to` y recibe el peso. Sin `to`, el pie no se mueve: solo cambia el peso (como el 2 y el 6 del básico).
- Como mucho un paso por tiempo. Los tiempos sin paso son pausas.
- Al terminar la cuenta, cada pie debe volver a su posición de `start` (con 1 cm de tolerancia), para que el paso se repita sin saltos.
- En la app, el pie viaja durante el tiempo anterior al suyo y cae justo en su número, igual que en el video.

## Música de la práctica (`rhythm`)

La app genera el ritmo en el teléfono, sin archivos de audio, y lo sincroniza con la cuenta. `rhythm` elige cuál:

```json
"rhythm": { "pattern": "salsa", "clave": "2-3" }
```

- `pattern`: `salsa` (clave, campana, conga y bajo) o `beat` (solo una campana en cada tiempo, con acento en 1 y 5).
- `clave`: `2-3` o `3-2`, el sentido de la clave en la salsa. Por defecto `2-3`. En `beat` no se usa.
- El tempo es el `bpm` de la lección; a 0.75x o 0.5x la música va igual de lenta.

## Validación

Al cargar, la app comprueba la versión, el rango de `bpm`, que cada cuadro tenga 132 valores, que los tiempos avancen, si hay `rhythm`, que el patrón y la clave existan y, si hay `floor`, que sus pasos sean válidos y cierren el ciclo. Si algo falla, la lección no aparece en la lista y al final se muestra la carpeta y el motivo.

Los campos desconocidos se ignoran, así que el formato puede crecer sin romper versiones anteriores de la app.
