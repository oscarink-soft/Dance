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
| `firstCountMs` | no | Milisegundo del video en el que suena el tiempo 1. |
| `video.file` | sí | Nombre del video dentro de la carpeta. |
| `video.width`, `video.height` | sí | Tamaño del video en píxeles. Hacen falta para calcular ángulos reales a partir de coordenadas normalizadas. |
| `video.mirrored` | no | `true` si el video ya viene espejado. |
| `source.kind` | no | `synthetic` (generado) o `mediapipe` (extraído de video). |
| `fps` | no | Cuadros por segundo de la secuencia. |
| `frames` | sí | Lista de cuadros, con `t` estrictamente creciente. |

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
- **Izquierda y derecha son las de la persona.** Si el instructor mira a la cámara, su lado izquierdo aparece a la derecha de la imagen.
- **Las coordenadas nunca van espejadas.** La app espeja al dibujar, en modo espejo.

## Validación

Al cargar, la app comprueba la versión, el rango de `bpm`, que cada cuadro tenga 132 valores y que los tiempos avancen. Si algo falla, la lección no aparece en la lista y al final se muestra la carpeta y el motivo.

Los campos desconocidos se ignoran, así que el formato puede crecer sin romper versiones anteriores de la app.
