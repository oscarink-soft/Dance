# Base de datos de la comunidad (Supabase)

Postgres de Supabase para las coreografías de la comunidad: cuentas, coreografías sobre canciones
de YouTube, calificaciones, comentarios, recomendaciones de canciones y moderación. El sitio
(`web/`) y la app hablan con esta base a través de la API de Supabase; la seguridad vive aquí,
en las reglas de cada tabla (RLS), no en los clientes.

## Estructura

```
supabase/
├── migrations/                 Esquema, en orden
│   ├── …_perfiles.sql          Perfiles, reglas aceptadas, búsqueda en español sin acentos
│   ├── …_canciones.sql         Canciones de YouTube (caché de 30 días) y recomendaciones
│   ├── …_coreografias.sql      Borrador, publicación validada, copiar pasos, límites
│   ├── …_calificaciones_y_comentarios.sql
│   ├── …_moderacion.sql        Reportes, ocultar sola con 3 reportes, suspender, registro
│   └── …_busqueda.sql          Tarjetas, búsqueda y el lesson.json que descarga la app
├── tests/database/             Pruebas pgTAP (corren igual en local y en Supabase)
└── local/                      Para probar sin Docker: Postgres temporal + lo mínimo de Supabase
```

## Modelo

| Tabla | Qué guarda | Quién escribe |
|---|---|---|
| `profiles` | Usuario, nombre, bio, rol (`user` / `moderator`), si aceptó las reglas (13 años o más), si está suspendido. Se crea sola al registrarse, sin el correo. | Cada quien su nombre, usuario y bio |
| `songs` | Id de YouTube, título y canal (caché de oEmbed, se borra a los 30 días), estilo, totales. | Solo el servidor, tras comprobar que el video existe y se puede insertar |
| `song_recommendations` | Una recomendación por persona y canción, con nota. | Miembros |
| `choreographies` | `draft` (lo que se edita, sin validar) y la versión publicada (título, canción, tramo, `timing`, `floor`, …), estado, versión, de dónde se copiaron los pasos y totales. | El borrador, su autor; lo publicado, solo `apply_publication()` |
| `ratings` | Estrellas (1–5) y dificultad (fácil, media, difícil). Una por persona; no a lo propio. | Miembros |
| `comments` | Texto, número de la cuenta al que se refiere (opcional) y un nivel de respuestas. Máximo 20 por hora. | Miembros |
| `reports` | Reporte de una coreografía o un comentario, uno por persona. Máximo 20 por día. | Miembros |
| `moderation_log` | Qué ocultó, devolvió o suspendió moderación (o el sistema). | Solo funciones |

"Miembro" = tiene sesión, aceptó las reglas y no está suspendido (`is_member()`).

### Publicar

1. El editor del sitio guarda el borrador en `choreographies.draft`.
2. La Edge Function `publish` arma el `lesson.json` (versión 2, solo pasos), lo valida con las
   mismas reglas que la app ([docs/formato-leccion.md](../docs/formato-leccion.md); casos en
   `docs/fixtures/coreografia/`), registra la canción si hace falta y llama a
   `apply_publication()`, que solo el servidor puede ejecutar.
3. `choreography_lesson(id)` devuelve ese mismo `lesson.json` para la app.

Una coreografía oculta (por 3 reportes de personas distintas o por moderación) no se puede volver
a publicar ni dejar de publicar hasta que moderación la revise.

### Búsqueda

`search_choreographies(q, estilo, nivel, bpm mínimo y máximo, canción, orden, límite, desde)`:

- `q` busca en título y descripción con la configuración `es_unaccent` (español, sin acentos,
  "básicos" encuentra "Básico") y, por parecido de palabras (trigramas), en el título de la
  coreografía y de la canción ("basco lateral" encuentra "Básico lateral").
- Orden `top`: promedio bayesiano, como si cada coreografía empezara con 5 votos de 3.5
  estrellas. `new`: las más nuevas. `relevance` (con `q`): lo que mejor coincide.

## Pruebas

Las pruebas son pgTAP. Prueban las reglas de seguridad actuando como cada rol: sin sesión,
con sesión de distintas personas, moderación y servidor.

En local, sin Docker ni la CLI de Supabase (Postgres 15 o más nuevo, con pgTAP y pg_prove):

```bash
supabase/local/test.sh
```

El script crea un Postgres temporal, aplica `local/supabase-stub.sql` (los roles de la API,
`auth.users` y `auth.uid()` como en Supabase) y las migraciones, corre las pruebas y lo borra.

Contra un proyecto de Supabase de pruebas (nunca el de producción: los ayudantes de las pruebas
crean cuentas):

```bash
supabase test db --linked
```
