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
| 2 | Cámara frontal espejada, detección de pose y esqueleto del usuario | Aprobada |
| 3 | Silueta guía sincronizada, velocidad, bucle y conteo | Aprobada |
| 4 | Comparación de poses, colores por segmento, puntaje y vista desde arriba | Aprobada |
| 5 | Script de extracción de poses desde video | Aprobada |
| 6 | Música de salsa sincronizada, controles de sonido, sincronizar el sonido y cuadrícula del piso | Aprobada |
| 7 | Comunidad: sitio web y plataforma (Supabase) para crear, publicar, calificar y comentar coreografías sobre canciones de YouTube | En curso |

Capturas de la Fase 1 (generadas con Roborazzi; todas en [`docs/screenshots/fase-1/`](docs/screenshots/fase-1/)):

<p>
  <img src="docs/screenshots/fase-1/01-lista-claro.png" width="220" alt="Lista de lecciones, tema claro">
  <img src="docs/screenshots/fase-1/03-detalle-claro.png" width="220" alt="Detalle de lección, tema claro">
  <img src="docs/screenshots/fase-1/05-detalle-oscuro.png" width="220" alt="Detalle de lección, tema oscuro">
</p>
<img src="docs/screenshots/fase-1/06-lista-tv-claro.png" width="668" alt="Lista de lecciones en televisor">

Capturas de la Fase 2 (todas en [`docs/screenshots/fase-2/`](docs/screenshots/fase-2/)). En la computadora no hay cámara: el fondo y el maniquí son dibujos hechos con la pose de la lección 1, y las cifras del panel de rendimiento son de ejemplo. El esqueleto naranja y los avisos sí son los componentes reales de la app.

<p>
  <img src="docs/screenshots/fase-2/01-permiso-camara.png" width="220" alt="Explicación antes de pedir la cámara">
  <img src="docs/screenshots/fase-2/03-espejo-listo.png" width="220" alt="Modo espejo con el panel de rendimiento">
  <img src="docs/screenshots/fase-2/04-espejo-alejate.png" width="220" alt="Aviso para alejarse">
</p>
<img src="docs/screenshots/fase-2/05-espejo-tv-lite.png" width="668" alt="Modo espejo en televisor tras pasar al modelo lite">

Capturas de la Fase 3 (todas en [`docs/screenshots/fase-3/`](docs/screenshots/fase-3/)). La cámara sigue siendo un dibujo. La silueta blanca translúcida la coloca el código real de la app sobre el maniquí. El video del instructor no se reproduce en la computadora: en su recuadro se ve la figura del instructor en el mismo instante.

<p>
  <img src="docs/screenshots/fase-3/01-espera-listo.png" width="220" alt="Listo: empieza solo con la cuenta">
  <img src="docs/screenshots/fase-3/02-entrada-cinco-seis-siete-ocho.png" width="220" alt="Entrada 5, 6, 7, 8">
  <img src="docs/screenshots/fase-3/03-bailando.png" width="220" alt="Bailando: silueta guía y cuenta">
</p>
<p>
  <img src="docs/screenshots/fase-3/04-bailando-controles.png" width="220" alt="Controles: pausa, velocidad, bucle y video">
  <img src="docs/screenshots/fase-3/07-pausa-automatica.png" width="220" alt="Pausa automática al salir del cuadro">
  <img src="docs/screenshots/fase-3/09-terminaste.png" width="220" alt="Fin de la práctica">
</p>
<img src="docs/screenshots/fase-3/05-tv-bailando.png" width="668" alt="Bailando en el televisor">

Capturas de la Fase 4 (todas en [`docs/screenshots/fase-4/`](docs/screenshots/fase-4/)). El maniquí hace la pose del instructor con el brazo izquierdo abajo y el antebrazo derecho girado. Los colores salen del comparador real de la app. Los puntajes de las pantallas finales son de ejemplo.

<p>
  <img src="docs/screenshots/fase-4/01-colores-bailando.png" width="220" alt="Colores por segmento mientras bailas">
  <img src="docs/screenshots/fase-4/03-puntaje-final.png" width="220" alt="Puntaje final con postura y brazos">
  <img src="docs/screenshots/fase-4/06-poca-luz.png" width="220" alt="Aviso de poca luz">
</p>
<img src="docs/screenshots/fase-4/04-puntaje-final-tv.png" width="668" alt="Puntaje final en el televisor">

La vista desde arriba, con el básico adelante y atrás: en el detalle de la lección, junto a la figura del instructor, y en un recuadro durante la práctica.

<p>
  <img src="docs/screenshots/fase-4/08-vista-superior-detalle.png" width="220" alt="Detalle con la vista desde arriba y los pasos en palabras">
  <img src="docs/screenshots/fase-4/11-vista-superior-entrada.png" width="220" alt="Entrada: pies en la salida y el 1 marcado">
  <img src="docs/screenshots/fase-4/12-vista-superior-bailando.png" width="220" alt="Bailando: el derecho atrás en el 5">
</p>
<img src="docs/screenshots/fase-4/10-vista-superior-detalle-tv.png" width="668" alt="Detalle en el televisor: de frente y desde arriba">

La Fase 5 no cambia pantallas. Agrega el extractor de lecciones: ver [Generar una lección desde un video](#generar-una-lección-desde-un-video).

Capturas de la Fase 6. El sonido no se ve en una captura: aquí están sus controles, en [`docs/screenshots/sonido/`](docs/screenshots/sonido/). El panel *Sonido* de la práctica, la sección *Sonido* de Ajustes y *Sincronizar el sonido* mientras se mide y con el resultado:

<p>
  <img src="docs/screenshots/sonido/01-panel-sonido.png" width="220" alt="Panel Sonido sobre la práctica: música, voz y sus volúmenes">
  <img src="docs/screenshots/sonido/03-ajustes-sonido.png" width="220" alt="Ajustes, sección Sonido con los ajustes guardados de cada salida">
  <img src="docs/screenshots/sonido/06-sincronizar-midiendo.png" width="220" alt="Sincronizar el sonido: toca con cada golpe, 9 de 16">
  <img src="docs/screenshots/sonido/07-sincronizar-resultado.png" width="220" alt="Resultado: JBL Flip 5 va con 180 ms de atraso, con ajuste fino">
</p>
<img src="docs/screenshots/sonido/02-panel-sonido-tv.png" width="668" alt="Panel Sonido en el televisor, con la voz apagada">

La cuadrícula del piso, en [`docs/screenshots/cuadricula/`](docs/screenshots/cuadricula/): en la vista desde arriba, bajo la figura del instructor en el detalle y bajo tu silueta en la práctica. El básico adelante y atrás usa 2 × 3 cuadros; el lateral, que recorre más piso, 4 × 3.

<p>
  <img src="docs/screenshots/cuadricula/01-detalle-adelante-atras.png" width="220" alt="Detalle con cuadrícula bajo el instructor y en la vista desde arriba">
  <img src="docs/screenshots/cuadricula/02-detalle-lateral.png" width="220" alt="Lateral: cuadrícula más ancha">
  <img src="docs/screenshots/cuadricula/04-practica-adelante.png" width="220" alt="Práctica: cuadrícula bajo la silueta, pie adelante">
</p>
<img src="docs/screenshots/cuadricula/07-practica-tv.png" width="668" alt="Cuadrícula bajo la silueta en el televisor">

## Requisitos

- JDK 17 o superior (probado con 21)
- Android SDK con la plataforma **Android 17 (API 37.2)**. Compose 1.13 la exige para compilar.
- Opcional, para generar lecciones: Python 3.10+, Pillow y ffmpeg
- Para usar la app: un teléfono con Android 8.0 o superior y cámara frontal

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

## Modo espejo

Al tocar *Practicar*, la app explica para qué usa la cámara y luego pide el permiso. Si lo niegas dos veces, Android ya no vuelve a preguntar; la pantalla cambia a un botón que abre los ajustes de la app.

Coloca el teléfono a la altura de la cintura, a 2 o 3 metros, de forma que te vea de la cabeza a los pies. Abajo aparece un aviso:

| Aviso | Qué significa |
|---|---|
| No te vemos | No hay una persona clara en la imagen. |
| Aléjate | Falta la cabeza o los pies. |
| Muévete al centro | El cuerpo se sale por un lado. |
| Acércate un poco | El cuerpo ocupa menos del 40 % del alto de la pantalla. |
| Listo | Cuerpo completo dentro de la imagen. |

El aviso solo tiene en cuenta la parte de la imagen que se ve en pantalla, que cambia según la proporción del teléfono o del televisor. Un aviso nuevo aparece si se mantiene 0.6 s, para que no parpadee.

Mientras practicas, la pantalla no se apaga y las barras del sistema se ocultan (desliza desde el borde para verlas).

### La práctica

No hay botón de empezar: cuando la app te ve completo durante 1 segundo, cuenta **5, 6, 7, 8** al tempo de la lección y en el **1** empiezas a bailar. Así puedes tocar el teléfono, caminar a tu lugar y arrancar sin volver.

- **Silueta guía**: la figura blanca translúcida es el instructor, del tamaño de tu cuerpo y parada donde tú estás. Se ajusta con tu torso y la posición media de tu cadera (suavizada en ~1.5 s, para que no tiemble ni te persiga). Si no hay nadie, aparece al centro para indicar dónde pararse.
- **Cuenta**: un número grande abajo (naranja en los tiempos con paso, gris en las pausas 4 y 8), la barra de 8 tiempos y la voz.
- **Video del instructor**: recuadro arriba a la derecha, sin sonido, espejado como tú y sincronizado con la cuenta. Se oculta con el botón *Video*.
- **Vueltas**: sin bucle, la práctica termina tras 4 vueltas; con *En bucle* sigue hasta que la pauses.
- **Velocidad**: 0.5×, 0.75× o 1×. Cambia la cuenta, la voz, la silueta y el video a la vez, sin perder el lugar.
- **Pausa automática**: si sales del cuadro más de 2 segundos (o cambias de app), se detiene. Al volver, cuenta otra vez 5, 6, 7, 8 y sigue **desde el inicio del compás** en que ibas, como en una clase.
- **Pausa manual**: *Pausar* no se reanuda sola; toca *Seguir* y colócate frente a la cámara.
- Mientras bailas, los controles se ocultan a los 4 segundos para que veas tus pies. Toca la pantalla para mostrarlos.

### Colores y puntaje

Mientras bailas, cada parte de tu esqueleto se pinta según qué tan parecida está a la del instructor:

| Color | Diferencia con el instructor |
|---|---|
| Verde | Hasta 20° |
| Amarillo | De 20° a 40° |
| Rosa (y más grueso) | Más de 40° |
| Blanco | Sin medir (esa parte no se ve bien) |

Cómo se compara:

- **Ángulos, no posiciones.** Se miden 10 ángulos en 2D: inclinación del torso, línea de hombros, y hombros, codos, caderas y rodillas de cada lado. Así no importa tu estatura ni dónde estés parado. Cada segmento toma el color del ángulo que lo mueve: el brazo, el del hombro; el antebrazo, el del codo; el muslo, el de la cadera; la pierna y el pie, el de la rodilla.
- **Tiempo de reacción.** Al seguir a alguien siempre vas un poco detrás. Tu pose se compara con la del instructor que mejor coincide entre 0.4 s antes y 0.15 s después (en tiempo real, a cualquier velocidad). Llegar más tarde que eso sí cuenta como error.
- **Sin parpadeo.** Las diferencias se suavizan (~150 ms) antes de elegir el color, y una parte que deja de verse vuelve a blanco a los 0.5 s.
- Solo se compara mientras bailas (no en la entrada 5, 6, 7, 8 ni en pausa) y con el cuerpo completo en cuadro.

**Puntaje** (0 a 100), al final y en la pausa:

- Cada medición da 100 % hasta 15° de diferencia y baja en línea recta hasta 0 % a los 60°.
- **Postura**: inclinación del torso, línea de hombros, caderas y rodillas. **Brazos**: apertura de cada brazo respecto al torso y codos. El total es el promedio de los dos.
- Hacen falta al menos 20 mediciones; si no, la pantalla final dice que no pudo medir y por qué.
- El consejo final señala el grupo más bajo si está 5 puntos o más por debajo del otro; con 90 o más, sugiere subir la velocidad o pasar a la siguiente lección.
- *Otra vez* empieza el puntaje desde cero.

**Poca luz:** si la cámara entrega menos de 20 cuadros por segundo durante 3 s, aparece un aviso arriba a la izquierda mientras esperas; se quita cuando pasa de 24 durante 3 s. Con poca luz la cámara alarga la exposición y la detección se vuelve lenta e imprecisa.

**Límite de la comparación en 2D:** los pasos hacia adelante y atrás (como el básico adelante-atrás) apenas cambian los ángulos vistos de frente. La comparación capta bien brazos, torso y pasos laterales, pero es menos exigente con la profundidad. Para *entender* la profundidad está la vista desde arriba; la comparación y el puntaje siguen siendo de frente.

### Vista desde arriba

Un mapa del piso, como los diagramas de pasos de una academia. Arriba está la pantalla: tú miras hacia allá, así que tu pie izquierdo queda a la izquierda.

- **Huellas**: el pie izquierdo en naranja y el derecho en blanco (en tinta oscura en el tema claro), con su letra *I* o *D*. Relleno = lleva el peso; solo contorno = está libre.
- **Números**: cada lugar donde cae un pie tiene un contorno punteado con sus tiempos (*3·6* = ahí cae en el 3 y en el 6). El siguiente paso se resalta.
- **Movimiento**: el pie viaja durante el tiempo anterior al suyo y cae justo en su número, igual que el instructor del video.
- **En la práctica**: recuadro arriba a la izquierda, frente al video. Sigue la cuenta y la velocidad. Durante la entrada 5, 6, 7 muestra los pies en la salida con el 1 marcado, y en el 8 el pie empieza a viajar. En pausa vuelve a la salida. El botón *Pasos* lo oculta; mientras está abierto el panel de FPS, se oculta solo.
- **En el detalle de la lección**: el mapa se mueve junto con la figura del instructor y debajo están los pasos en palabras (*Izquierdo adelante*, *Derecho recibe el peso, sin moverse*…). En el televisor, la figura y el mapa van lado a lado.

Los pasos salen del campo `floor` de `lesson.json` (posiciones en centímetros; ver [formato](docs/formato-leccion.md#pasos-vistos-desde-arriba-floor)). Una lección sin `floor` simplemente no muestra la vista superior.

**Cuadrícula del piso.** Cuadros de 20 cm, como las baldosas de un salón, para ver la profundidad y hacia dónde va cada pie:

- Cubre solo el piso que usan los pies, así que su tamaño dice cuánto se mueve el paso: el básico adelante y atrás ocupa 2 × 3 cuadros y el lateral 4 × 3. Si un paso necesitara más de 8 cuadros por lado, pasan a 40 cm (u 80 o 160). Debajo del mapa se dice cuánto mide cada cuadro.
- Una línea pasa justo entre los pies, y los pies de salida quedan en el centro de una fila.
- En el detalle de la lección se dibuja también en perspectiva, en el piso bajo el instructor; en la práctica, bajo tu silueta (con el botón *Pasos*). La perspectiva se mide por lección: dónde caen las suelas del instructor en el video en cada tiempo, comparado con los centímetros de `floor`. Si no alcanza para medirla (el lateral apenas se mueve hacia el fondo), se usa una inclinación típica de una cámara a 1 m de alto.
- Sigue la perspectiva de la cámara del instructor, no la tuya: si tu teléfono está más alto o más bajo, la cuadrícula bajo tu silueta no coincide exactamente con tu piso. Sirve para leer la dirección de los pasos, no como medida.

### Música y voz

La práctica suena como una clase: un ritmo de fondo y la cuenta en voz alta.

- **El ritmo lo genera la app**, sin archivos de audio ni licencias. En salsa: clave (2-3 por defecto, 3-2 si la lección lo pide), campana, conga y bajo. Los demás estilos llevan una campana en cada tiempo, con acento en el 1 y el 5. Lo elige el campo `rhythm` de `lesson.json` ([formato](docs/formato-leccion.md#música-de-la-práctica-rhythm)).
- **Entrada**: con música son 8 tiempos: del 1 al 4 solo suena el ritmo y en el 5 la voz dice *5, 6, 7, 8*. Sin música, la entrada es de 4 tiempos, como antes.
- **Mientras bailas**: la voz dice cada tiempo encima de la música, y la música baja un poco mientras habla.
- **Velocidad**: a 0.75x o 0.5x la música va igual de lenta y sin cambiar de tono. El cambio es al instante, sin cortes.
- **Pausa o salir del cuadro**: la música se desvanece en 0.3 s. Al volver, entra con la cuenta. **Al terminar**: un golpe final en el 1 y se desvanece.
- **Una llamada** (u otra app que toma el audio) pausa la práctica; se sigue con el botón. Al empezar a sonar, la app pide el audio: Spotify y otras apps se pausan.
- **Controles**: el botón *Sonido* de la práctica abre un panel con *Música* y *Voz*, cada una con su interruptor y su volumen. Lo mismo está en *Ajustes → Sonido*. Todo se guarda. Con el control de la tele: arriba y abajo recorren las filas; izquierda y derecha cambian el volumen. En la tele y con el teléfono acostado, Música y Voz van lado a lado; con el teléfono acostado, mientras el panel está abierto se oculta el número de la cuenta (la voz sigue contando).

**Sincronía.** Ritmo y voz salen mezclados por un mismo canal (`AudioTrack`) y se colocan con el reloj de la sesión, el mismo que mueve la silueta y la cuenta. La app pregunta al sistema cuándo se oye de verdad cada muestra y lo compensa. Si el teléfono no puede abrir ese canal, la cuenta suena suelta con `SoundPool`, como en la Fase 3, y sin música.

**La voz.** Decir "uno" con el sintetizador en el momento llegaría tarde: tarda de 100 a 400 ms y varía. Por eso la primera vez la app genera las palabras de la cuenta con la voz de Google del teléfono, guarda cada una como archivo y le quita el silencio inicial; luego las mezcla con la música en el instante exacto. Si el teléfono no tiene voz en español (Ajustes → Sistema → Idioma → Salida de texto a voz), suena un clic de metrónomo, más fuerte en el 1 y el 5. El sonido usa el volumen multimedia, así que también se oye en el televisor al transmitir.

### Sincronizar el sonido

Cada salida de audio tarda distinto en sonar: la bocina del teléfono casi nada, una bocina Bluetooth 150 a 300 ms y una tele por HDMI depende del modelo. Si los golpes se oyen después de que la silueta se mueve, hay que sincronizar. Está en *Ajustes → Sonido* y en el panel *Sonido* de la práctica.

1. Suena la clave cada 0.8 s. Toca la pantalla (o presiona OK en el control) con cada golpe, 16 veces. Mientras mides, el círculo se ilumina con tu toque, no con el golpe, para que sigas el sonido y no la pantalla.
2. La app descarta los toques que se salen (un toque doble, una distracción) y promedia el resto. Si quedan menos de 10 o están muy dispersos, pide repetir.
3. El resultado se guarda al instante: *"Tu bocina va 180 ms atrasada; ya lo compenso."* Con Bluetooth, que puede ser bocina o audífonos, dice el nombre del aparato: *"JBL Flip 5 va con 180 ms de atraso; ya lo compenso."*
4. **Ajuste fino**: la clave sigue sonando y un círculo destella con cada golpe, ya compensado. Si no coinciden, ajusta de 10 en 10 ms. Esto compensa también lo que tarda la pantalla (o la tele) en mostrar la imagen.

El ajuste se guarda **por salida**: bocina del teléfono, audífonos con cable, cada aparato Bluetooth por su nombre, HDMI y USB. Al cambiar de salida, la app usa el ajuste de esa salida. Los ajustes guardados se ven en *Ajustes → Sonido*.

### Medir el rendimiento (FPS)

Toca **FPS**, arriba a la derecha, para abrir el panel de rendimiento. Sigue el camino de cada cuadro, de la cámara al esqueleto:

| Medida | Qué es | Si es baja |
|---|---|---|
| **Sensor** | Cuadros por segundo que saca la cámara. La app pide 30 fijos. | Con poca luz algunas cámaras bajan igual: más luz. |
| **Análisis** | Cuadros que llegan a prepararse. | Si es menor que *Sensor*, preparar cada cuadro es lento. |
| **Preparación** | Milisegundos para convertir un cuadro y enviarlo a MediaPipe. | Más de 30 ms limita el análisis. |
| **Imagen** | Tamaño del cuadro analizado (se pide 640 × 360). | Si es mucho mayor, la preparación se encarece. |
| **Poses** | Poses por segundo que devuelve MediaPipe. Es la cifra que importa: el esqueleto se mueve a esta velocidad. | Si es menor que *Análisis*, el límite es el modelo: prueba `lite` o cambia de GPU a CPU. |
| **Inferencia** | Milisegundos desde que se toma el cuadro hasta que llega su pose (promedio de los últimos 30). | El esqueleto va este tiempo por detrás de ti. |

Debajo hay dos selectores:

- **Acelerador**: GPU o CPU. Por defecto se intenta la GPU y, si falla, la CPU. En teléfonos con GPU modesta la CPU puede ser más rápida: compáralos.
- **Modelo**: `full` (más preciso) o `lite` (más rápido). Se empieza con `full`; si va a menos de 15 poses por segundo durante 3 segundos seguidos, la app pasa sola a `lite`. Al elegir uno a mano, ya no cambia solo.

Las mismas cifras se escriben en Logcat cada 2 segundos, con el panel abierto o cerrado, junto con el rango de cuadros por segundo que se le pidió a la cámara:

```bash
adb logcat -s DanceFps
```

```
I DanceFps: Cuadros por segundo pedidos: 30..30 de 15..30, 30..30
I DanceFps: sensor=30.0 fps  analisis=29.8 fps  prep=6 ms  img=360x640  pose=27.4 fps  inferencia=24 ms  modelo=full  GPU
```

### Modelos de pose

Los modelos de MediaPipe Pose Landmarker (`full`, 9 MB, y `lite`, 5.6 MB) van dentro de la app, en `app/src/main/assets/models/`, para funcionar sin conexión. Los publica Google con licencia Apache 2.0. Para actualizarlos:

```bash
tools/models/download_models.sh
```

## Sitio web (comunidad)

El sitio vive en [`web/`](web/) (Next.js) y la base de datos en [`supabase/`](supabase/). Por ahora tiene el **editor de coreografías** (`/crear`); explorar, calificar, comentar, cuentas y publicar llegan en los siguientes pasos de la Fase 7.

El editor tiene cuatro pasos y deja el video y la cuenta siempre a la vista:

1. **Canción**: se pega el enlace de YouTube (youtu.be, watch, shorts, music…). Si quien subió el video no permite verlo fuera de YouTube, el editor lo dice. Si alguien ya marcó el tiempo de esa canción, se puede usar.
2. **Tiempo**: se toca la barra espaciadora (o el botón) en cada 1. El sitio ajusta una recta a los toques: el tempo sale de la pendiente y el primer 1 de la recta, y los toques que se van lejos se descartan (la misma regla que *Sincronizar el sonido* de la app). Después se afina con ±0.1 bpm y ±10 ms, con un clic en cada tiempo para oírlo junto a la canción. También se marca el tramo que se baila y los cambios de tempo, que se ajustan al tiempo más cercano.
3. **Pasos**: la vista desde arriba sobre una cuadrícula de 20 cm (con guías de 5 cm). Se elige el tiempo y el pie, y se hace clic o se arrastra donde cae; las flechas lo mueven 5 cm. Hay plantillas (básico adelante y atrás, lateral, cumbia, en su lugar), los pasos en palabras como en la app y un aviso, con arreglo rápido, si un pie no vuelve a su lugar. La vista previa se mueve con la canción.
4. **Publicar**: título, descripción y nivel, y la revisión con el mismo validador que la app.

El borrador se guarda en el navegador. Claro por defecto y oscuro como segunda opción.

Capturas del editor, en [`docs/screenshots/fase-7/`](docs/screenshots/fase-7/). En este entorno YouTube está bloqueado, así que las capturas y las pruebas usan un **reproductor de prueba** que lleva el tiempo sin video ni sonido; el sitio publicado usa el reproductor oficial de YouTube.

<img src="docs/screenshots/fase-7/web-02-tiempo-claro.png" width="668" alt="Editor: marcar el tiempo con toques">
<img src="docs/screenshots/fase-7/web-03-pasos-claro.png" width="668" alt="Editor: los pasos sobre la cuadrícula, con la vista previa">
<p>
  <img src="docs/screenshots/fase-7/web-08-telefono-pasos-claro.png" width="220" alt="Editor en el teléfono">
  <img src="docs/screenshots/fase-7/web-09-telefono-pasos-oscuro.png" width="220" alt="Editor en el teléfono, tema oscuro">
</p>

### Correr el sitio

Necesita Node 22.12 o más nuevo.

```bash
cd web && npm ci
```

```bash
npm run dev
```

Abre <http://localhost:3000/crear>. Para probar sin YouTube (reproductor y comunidad de prueba):

```bash
NEXT_PUBLIC_PLAYER=demo NEXT_PUBLIC_COMMUNITY=demo npm run dev
```

### Pruebas del sitio

```bash
npm run lint && npm run typecheck && npm test
```

```bash
npm run e2e
```

- `npm test` (Vitest): el validador con los **mismos casos que la app** (`docs/fixtures/coreografia/validacion.json`) y la cuenta sobre la canción con `tiempos.json`; los pasos desde arriba y la cuadrícula con las mismas situaciones que las pruebas de la app; el ajuste de los toques (error de cada toque, toque perdido, toque doble, toques disparejos, tempo fuera de rango); enlaces de YouTube; el borrador; el editor de pasos (ajuste a 5 cm, el pie que vuelve a su lugar aunque arranque a ±8 cm) y que la copia para Supabase esté al día.
- `npm run e2e` (Playwright, con el reloj de la página controlado): marcar el tiempo con 8 toques y ver la cuenta seguir a la canción, ajuste fino y cambios de tempo, el tramo demasiado corto, dibujar pasos con clic y flechas, el aviso del pie que no vuelve, plantillas, publicar con lo que falta, el borrador guardado, el video que no se puede insertar, enlaces que no son de YouTube y el tema oscuro. También genera las capturas y revisa que en el teléfono nada se salga por el costado.

La lógica de las coreografías (`web/src/lib/choreography/`) se copia a `supabase/functions/_shared/choreography/` con `npm run sync:shared`, para que el servidor valide con el mismo código.

## Pruebas

```bash
./gradlew testDebugUnitTest
```

Corre las pruebas unitarias y dibuja todas las pantallas con Robolectric para detectar fallos. Cubren:

- lectura del JSON, repositorio de lecciones y tiempos de la cuenta;
- encuadre (cuerpo completo, recorte de pantalla, aviso estable), medición de FPS, cambio automático a `lite` y mapeo de la imagen de la cámara a la pantalla con recorte y espejo;
- sesión de práctica: reloj a distintas velocidades, entrada 5-6-7-8, cada número de la voz una sola vez y adelantado, vueltas, bucle, pausas manual y automática (retoma al inicio del compás), fin y reinicio;
- colocación de la silueta guía (escala por torso, lados sin invertir, suavizado, posición sin usuario);
- sincronía del video (corrección por velocidad, saltos con espera, cruce del bucle);
- recorte del silencio de los WAV de la voz y el clic de respaldo;
- ángulos del cuerpo (signo con el espejo, partes que no se ven, inclinación del torso);
- comparación con ventana de reacción (va detrás, va adelante, demasiado tarde, cruce del ciclo, ventana según la velocidad);
- colores por segmento (umbrales, suavizado, olvido), puntaje (créditos, grupos, mínimo de mediciones, grupo más bajo) y aviso de poca luz;
- vista desde arriba: posición de cada pie en cada tiempo y a medio paso, peso, paso siguiente, vuelta del 8 al 1, números agrupados (*3·6*), pasos en palabras, qué mostrar en la entrada y en pausa, lectura y validación de `floor` (el ciclo debe cerrar) y que cada paso vaya hacia el mismo lado que los tobillos del instructor;
- música: patrones de salsa (clave 2-3 y 3-2) y de campana; mezclador con cada golpe en la muestra exacta, a cualquier velocidad, entrada de 8 tiempos, voz encima de la música, desvanecido al pausar y final en el 1; compensación de la demora de la salida; cálculo de *Sincronizar el sonido* (atraso, toques que se salen, toques disparejos) y lectura del campo `rhythm`;
- cuadrícula del piso: tamaño según el movimiento (2 × 3 en adelante y atrás, 4 × 3 en lateral), cuadros más grandes cuando no caben, y la perspectiva medida en las lecciones incluidas (los pies del instructor caen sobre la cuadrícula);
- *Sincronizar el sonido*: medir, guardar por salida, ajuste fino con límites, empezar de nuevo si cambia la salida, sin salida de audio, y que un valor viejo guardado no pise el ajuste nuevo;
- controles de sonido: cambio al instante, volumen guardado al soltar, al cerrar el panel o al salir (en la tele no hay "soltar");
- ViewModels de lista, detalle, ajustes y modo espejo (con detector de pose y sonido simulados; la sesión usa la lección 1 real). En la práctica completa: bailar igual que el instructor da todo verde y 95 o más; con los brazos abajo, los codos salen en rosa y *Brazos* queda como el grupo más bajo; fuera de cuadro no suma; *Otra vez* reinicia el puntaje.

La cámara, MediaPipe, la voz del teléfono, la salida de audio y el reproductor de video no corren en la computadora: se prueban en el teléfono.

El extractor de lecciones tiene sus propias pruebas, en Python. No necesitan MediaPipe, solo numpy y ffmpeg:

```bash
python3 -m unittest discover -s tools/pose_extractor/tests -t tools/pose_extractor
```

Cubren el relleno y suavizado, la ubicación y elección de la vuelta, el cierre del bucle, la detección del bpm, la vista superior (con un bailarín sintético que sigue los pasos como la app, con ruido) y la validación con las reglas de la app. También corren el proceso completo con un video real y un detector simulado.

Para regenerar las capturas de pantalla en `docs/screenshots/`:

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

### Generar una lección desde un video

`tools/pose_extractor/extract_lesson.py` recibe el video de un instructor y deja la lección lista en los assets: `lesson.json` y `video.mp4` con una vuelta de la cuenta, más una propuesta de los pasos vistos desde arriba.

```bash
python3 -m venv .venv
.venv/bin/pip install -r tools/pose_extractor/requirements.txt   # y ffmpeg instalado en el sistema
.venv/bin/python tools/pose_extractor/extract_lesson.py clase.mp4 \
    --bpm 100 --first-count 3.25 --id salsa-basico-cruzado --title "Básico cruzado" \
    --preview revision.mp4
```

- `--first-count` es el segundo del video en el que cae un 1.
- El script detecta la pose en cada cuadro con el mismo modelo de MediaPipe que la app y elige la vuelta más representativa. La recorta para que el 1 quede en el primer cuadro y valida la lección con las reglas de la app.
- `revision.mp4` muestra el esqueleto y la cuenta dibujados, para comprobar que los números caen con los pies.
- La vista superior es una propuesta: revísala en el detalle de la lección antes de publicarla.

Todas las opciones, cómo grabar al instructor y cómo se calcula la vista superior están en [`tools/pose_extractor/README.md`](tools/pose_extractor/README.md).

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
├── domain/practice/     Encuadre, FPS, cambio de modelo, mapeo cámara → pantalla,
│                        sesión (reloj, cuenta, pausas), silueta guía, sincronía del video,
│                        aviso de poca luz
├── domain/scoring/      Ángulos del cuerpo, comparación con el instructor, colores y puntaje
├── domain/floor/        Pasos vistos desde arriba: dónde está cada pie en cada instante,
│                        cuadrícula del piso y su perspectiva en el video
├── audio/               Ritmo e instrumentos generados, mezclador, salida AudioTrack con
│                        compensación de latencia, voz de la cuenta y su respaldo con
│                        SoundPool, cálculo de "Sincronizar el sonido"
├── data/lesson/         DTO del JSON, LessonParser (valida), AssetLessonRepository
├── data/settings/       Tema y sonido (DataStore)
├── camera/              FrontCamera: vista previa y análisis de cuadros con CameraX
├── pose/                PoseDetector y su implementación con MediaPipe (GPU → CPU)
└── ui/
    ├── theme/           Paleta "Mango y Caribe", tipografía, espaciado
    ├── components/      CountBar (barra de 8 tiempos), PoseFigure, FloorMap (vista desde
    │                    arriba) y los pasos en palabras, botones
    ├── navigation/      Navigation 3
    ├── lessons/         Lista de lecciones
    ├── lessondetail/    Detalle con vista previa animada del instructor y vista desde arriba
    ├── practice/        Modo espejo: permiso, cámara, esqueleto con colores, silueta,
    │                    cuenta, controles, video del instructor (Media3), vista desde
    │                    arriba, puntaje,
    │                    avisos, panel de FPS, panel Sonido
    ├── sound/           Sincronizar el sonido; deslizador de volumen
    └── settings/        Tema claro / oscuro y sonido
tools/pose_extractor/    Extractor de lecciones desde video (Python + MediaPipe) y sus pruebas
tools/synthetic/         Generador de lecciones de ejemplo
tools/models/            Descarga de los modelos de MediaPipe
docs/                    Formato de lección, casos compartidos app/sitio y capturas
web/                     Sitio de la comunidad (Next.js): editor de coreografías
supabase/                Base de datos de la comunidad: migraciones, pruebas pgTAP y
                         lógica compartida para las funciones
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
- CameraX 1.7.0
- Media3 (ExoPlayer y `media3-ui-compose`) 1.11.1
- MediaPipe Tasks Vision 1.2.3. La 1.3.0 es más nueva, pero exige Android 9 (minSdk 28); la 1.2.3 es la última que funciona desde Android 8.0, como pide el proyecto.
- Robolectric 4.18.1 y Roborazzi 1.81.0

El sitio fija sus versiones en `web/package.json`, tomadas de la plantilla oficial de `create-next-app` 16.5.1: Next.js 16.5.1, React 19.3.1, TypeScript 5.9.3, ESLint 10.16.0, Vitest 5.1.2, Playwright 1.63.0, `@supabase/supabase-js` 2.120.0 y `@supabase/ssr` 0.12.7.
