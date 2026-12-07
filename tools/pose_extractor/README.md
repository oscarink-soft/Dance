# Extractor de lecciones

Convierte el video de un instructor en una lección de la app: `lesson.json` (formato 1) y `video.mp4` con una vuelta de la cuenta.

1. Detecta la pose en cada cuadro con MediaPipe Pose Landmarker. Usa el mismo modelo que la app (`pose_landmarker_full.task`), en modo video.
2. Limpia la señal:
   - rellena huecos de hasta 0.25 s;
   - suaviza sin adelantar ni atrasar los movimientos.
3. Busca todas las vueltas de 8 tiempos que caben en el video, a partir del 1 que le indicas, y elige la más parecida al baile típico.
4. Recorta esa vuelta del video y de las poses. El 1 queda en el primer cuadro, y video y poses duran exactamente lo que dura la cuenta a ese bpm, así la app los repite sin que se corra la cuenta.
5. Reparte a lo largo de la vuelta la pequeña diferencia entre el final y el principio, para que el bucle no salte.
6. Propone los pasos vistos desde arriba (`floor`) y los tiempos con paso (`stepCounts`).
7. Valida la lección con las mismas reglas que la app y la escribe.

## Instalar

Hace falta Python 3.10 o más nuevo y ffmpeg (con ffprobe) en el PATH.

```bash
python3 -m venv .venv
.venv/bin/pip install -r tools/pose_extractor/requirements.txt
```

Probado con Python 3.13, mediapipe 1.3.0 y numpy 2.5.

En un Linux sin escritorio (un servidor), MediaPipe además necesita las librerías de OpenGL ES (`sudo apt install libegl1 libgles2`).

## Usar

```bash
.venv/bin/python tools/pose_extractor/extract_lesson.py clase.mp4 \
    --bpm 100 --first-count 3.25 \
    --id salsa-basico-cruzado --title "Básico cruzado" \
    --description "Cruzas el izquierdo por delante en el 1…" \
    --preview revision.mp4
```

- `--bpm`: tiempos por minuto de la música.
- `--first-count`: segundo del video en el que cae **un 1**, cuando el pie llega al piso. Cualquier 1 sirve: el script toma las vueltas desde ahí en adelante. Si tienes dudas, abre el video en un editor y busca el cuadro exacto.
- `--id`, `--title`: identificador (minúsculas y guiones) y título en español. Opcionales: `--title-en`, `--description`, `--description-en`, `--level`, `--order`, `--style`.

Por defecto escribe en `app/src/main/assets/lessons/<id>/`, así la lección aparece en la app la próxima vez que la compiles. Con `--out` eliges otra carpeta. Si la carpeta ya existe, pide `--force`.

Otras opciones:

| Opción | Para qué |
|---|---|
| `--preview revision.mp4` | Video de la vuelta recortada con el esqueleto y el número de cada tiempo dibujados (naranja = tiempo con paso). Sirve para revisar que la cuenta coincide con los pies. Los puntos que MediaPipe no ve y estima se dibujan finos y grises. No va en la carpeta de la lección. |
| `--cycle N` | Recortar la vuelta N (1 = la que empieza en `--first-count`) en lugar de la que elige el script. |
| `--start`, `--end` | Analizar solo ese tramo del video (segundos). Útil si el video tiene explicación antes o después. |
| `--mirrored` | El video está espejado (grabado con la cámara frontal). Cada cuadro se voltea antes de detectar, así la izquierda y la derecha son las de la persona. El video se guarda tal cual, con `"mirrored": true`. |
| `--clave 3-2` | Sentido de la clave en la música que toca la app (`2-3` o `3-2`; por defecto `2-3`). Solo con `--style salsa`, que escribe `"rhythm": {"pattern": "salsa", "clave": …}`. |
| `--step-counts 1,2,3,5,6,7` | Tiempos con paso, si no quieres los que salen de la vista superior. |
| `--floor pasos.json` | Usar una vista superior escrita a mano (un objeto `floor`, o un `lesson.json` del que se toma el suyo). |
| `--no-floor` | No incluir la vista superior. |
| `--model archivo.task` | Otro modelo de MediaPipe. El `heavy` es más preciso y más lento; como esto se corre una sola vez por lección, conviene usarlo (ver abajo). |

Para usar el modelo `heavy` (no va dentro de la app; solo se usa aquí):

```bash
curl -fL -o /tmp/pose_landmarker_heavy.task \
  https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_heavy/float16/latest/pose_landmarker_heavy.task
.venv/bin/python tools/pose_extractor/extract_lesson.py clase.mp4 … --model /tmp/pose_landmarker_heavy.task
```

## Lo que muestra al terminar

```
Vueltas (1 = la que empieza en --first-count):
  vuelta  inicio   persona  piernas  diferencia
       1    2.10s    100%     0.99        0.00  <- elegida
       2    6.90s    100%     0.99        0.00
       …
Repetición del movimiento: ~100.0 bpm (parecido entre vueltas 1.00)

Vista superior (propuesta, con 5 vuelta(s)); salida: izquierdo [-8, 0], derecho [8, 0] cm
   1  Izquierdo adelante (16 cm)
   2  Derecho recibe el peso, sin moverse
   3  Izquierdo vuelve a su lugar
   5  Derecho atrás (16 cm)
   6  Izquierdo recibe el peso, sin moverse
   7  Derecho vuelve a su lugar
  pausa en: 4, 8
stepCounts: [1, 2, 3, 5, 6, 7]
```

- **persona**: en qué parte de la vuelta se detectó a alguien. Las vueltas con menos de 90 % no se eligen.
- **piernas**: visibilidad media de cadera, rodillas y pies, de 0 a 1. Si es baja, los pies quedan fuera de cuadro o tapados.
- **diferencia**: cuánto se aparta esa vuelta del baile típico, en largos de torso. La elegida es la más parecida. Las muy distintas (por ejemplo, cuando el instructor deja de bailar) no se usan para la vista superior.
- **Repetición del movimiento**: cada cuánto se repiten los pies, traducido a bpm. Si no coincide con `--bpm`, aparece un aviso.

Los avisos explican qué revisar. Por ejemplo:

- el bpm no coincide con el movimiento;
- el final de la vuelta no empalma con el principio (revisa `--first-count`);
- en un tiempo no está claro qué pie lleva el peso;
- un pie no volvía a su lugar.

## La vista superior

Los puntos 3D de MediaPipe están centrados en la cadera. Dicen dónde está cada pie respecto del cuerpo, pero no cuánto se movió el cuerpo por el piso. Por eso la propuesta usa la misma regla del formato: en cada tiempo, a lo sumo un pie da un paso, ese pie recibe el peso y el otro se queda donde estaba.

En cada tiempo de cada vuelta se miden dos cosas, y luego se toma la mediana de todas las vueltas:

- **La separación entre los pies**, en el momento en que están más quietos: el pie ya se asentó y el siguiente todavía no salió.
- **Qué pie lleva el peso**: el que queda más debajo de la cadera y apoyado.

Con eso se decide cada tiempo:

- Si la separación cambió al menos 5 cm, dio un paso el pie que recibió el peso, y cae a esa distancia del otro.
- Si la separación no cambió pero el peso pasó al otro pie, es un cambio de peso (sin `to`).
- Si nada cambió, es una pausa.

Un paso que cae a 4 cm o menos de un lugar donde ese pie ya estuvo se ajusta a ese lugar. Así, "vuelve a su lugar" queda exacto. Al final, si un pie no volvió a su posición de salida, su último paso lo devuelve (la app lo exige para repetir la vuelta), y se avisa.

**Revísala siempre** en el detalle de la lección, en la app, antes de publicarla. Con una sola cámara, la profundidad (adelante y atrás) es la medida menos precisa de MediaPipe. Si algo está mal, corrige `floor` en `lesson.json` a mano. El formato está en [`docs/formato-leccion.md`](../../docs/formato-leccion.md). También puedes volver a correr el script con `--floor`.

## Cómo grabar al instructor

- Grábalo de frente, con el cuerpo entero en cuadro todo el tiempo (cabeza y pies), y con la cámara fija a la altura de la cintura.
- Usa luz pareja, un fondo liso y ropa que contraste con el fondo. Los pies tienen que verse: nada de pantalón que cubra el zapato.
- Graba al menos 4 vueltas seguidas del paso, a un bpm constante. Con varias vueltas, la elección y la vista superior son más confiables.
- Si cuentas en voz alta o suena la música, es más fácil encontrar el 1 exacto. El video de la lección se guarda sin audio: la app pone su propia cuenta.

## Pruebas

```bash
python3 -m unittest discover -s tools/pose_extractor/tests -t tools/pose_extractor
```

No necesitan MediaPipe, solo numpy (y ffmpeg para las de video). Cubren:

- relleno y suavizado;
- ubicación de las vueltas, con un bpm que no da cuadros enteros;
- elección de la vuelta;
- cierre del bucle y detección del bpm;
- la vista superior, con un bailarín sintético que sigue los pasos igual que la app: con ruido parecido al de MediaPipe, si se desplaza por el piso, y en casos dudosos;
- la validación, con las reglas de la app;
- el proceso completo con un video real hecho con ffmpeg y un detector simulado. Comprueba que cada cuadro del video recortado y cada pose corresponden al mismo instante.
