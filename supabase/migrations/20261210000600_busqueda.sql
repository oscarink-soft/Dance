-- Comunidad, parte 6: tarjetas, búsqueda y el lesson.json que descarga la app.

-- Una coreografía lista para mostrar: con su autor y su canción. security_invoker: respeta las
-- reglas de quien consulta (anónimo solo ve publicadas).
create view public.choreography_cards with (security_invoker = true) as
select
  c.id,
  c.short_id,
  c.status,
  c.hidden_reason,
  c.title,
  c.description,
  c.style,
  c.level,
  c.bpm,
  c.counts_per_cycle,
  c.version,
  c.published_at,
  c.forked_from,
  c.rating_count,
  round(c.rating_sum::numeric / nullif(c.rating_count, 0), 2) as rating_avg,
  c.rating_score,
  c.difficulty_easy,
  c.difficulty_medium,
  c.difficulty_hard,
  c.comment_count,
  c.author_id,
  p.username as author_username,
  p.display_name as author_name,
  c.song_id,
  s.youtube_id,
  s.title as song_title,
  s.channel as song_channel
from public.choreographies c
join public.profiles p on p.id = c.author_id
left join public.songs s on s.id = c.song_id;

revoke all on table public.choreography_cards from anon, authenticated;
grant select on table public.choreography_cards to anon, authenticated;

-- Buscar coreografías publicadas.
-- - q: palabras del título o la descripción (sin importar acentos), o parte del título de la
--   coreografía o de la canción con errores de escritura ("basco lateral").
-- - Filtros opcionales: estilo, nivel, rango de bpm, canción.
-- - Orden: relevance (con q; sin q, como top), top (promedio bayesiano) o new.
create function public.search_choreographies(
  q text default null,
  p_style text default null,
  p_level public.lesson_level default null,
  p_bpm_min integer default null,
  p_bpm_max integer default null,
  p_song_id bigint default null,
  p_sort text default 'relevance',
  p_limit integer default 20,
  p_offset integer default 0
)
returns setof public.choreography_cards
language sql
stable
security invoker
set search_path = ''
as $$
  with query as (
    select
      nullif(btrim(q), '') as text,
      public.f_unaccent(lower(nullif(btrim(q), ''))) as plain,
      websearch_to_tsquery('public.es_unaccent', coalesce(q, '')) as ts
  )
  select cc.*
  from public.choreography_cards cc
  join public.choreographies c on c.id = cc.id
  cross join query
  where cc.status = 'published'
    and (p_style is null or cc.style = p_style)
    and (p_level is null or cc.level = p_level)
    and (p_bpm_min is null or cc.bpm >= p_bpm_min)
    and (p_bpm_max is null or cc.bpm <= p_bpm_max)
    and (p_song_id is null or cc.song_id = p_song_id)
    and (
      query.text is null
      or c.search_doc @@ query.ts
      or query.plain operator(extensions.<%) public.f_unaccent(lower(cc.title))
      or query.plain operator(extensions.<%) public.f_unaccent(lower(coalesce(cc.song_title, '')))
    )
  order by
    case when p_sort = 'new' then cc.published_at end desc nulls last,
    case when p_sort = 'relevance' and query.text is not null then
      ts_rank(c.search_doc, query.ts)
      + greatest(
          extensions.word_similarity(query.plain, public.f_unaccent(lower(cc.title))),
          extensions.word_similarity(query.plain, public.f_unaccent(lower(coalesce(cc.song_title, ''))))
        )
    end desc nulls last,
    cc.rating_score desc,
    cc.published_at desc,
    cc.id
  limit least(greatest(coalesce(p_limit, 20), 1), 50)
  offset greatest(coalesce(p_offset, 0), 0);
$$;

grant execute on function public.search_choreographies(text, text, public.lesson_level, integer, integer, bigint, text, integer, integer) to anon, authenticated;

-- El lesson.json (versión 2, solo pasos) de la última versión publicada, el mismo formato que lee
-- la app (docs/formato-leccion.md). null si no existe o quien consulta no la puede ver.
create function public.choreography_lesson(p_id uuid)
returns jsonb
language sql
stable
security invoker
set search_path = ''
as $$
  select jsonb_build_object(
    'formatVersion', 2,
    'id', 'c-' || c.short_id,
    'style', c.style,
    'level', c.level,
    'title', jsonb_build_object('es', c.title),
    'description', jsonb_build_object('es', c.description),
    'bpm', c.bpm,
    'countsPerCycle', c.counts_per_cycle,
    'stepCounts', to_jsonb(c.step_counts),
    'floor', c.floor,
    'song', jsonb_build_object(
      'youtube', s.youtube_id,
      'startMs', c.song_start_ms,
      'endMs', c.song_end_ms,
      'timing', c.timing
    ),
    -- La app ignora lo que no conoce; esto es para mostrar el crédito y saber si hay versión nueva.
    'community', jsonb_build_object(
      'shortId', c.short_id,
      'version', c.version,
      'author', p.username,
      'forkedFrom', (select f.short_id from public.choreographies f where f.id = c.forked_from)
    )
  )
  from public.choreographies c
  join public.songs s on s.id = c.song_id
  join public.profiles p on p.id = c.author_id
  where c.id = p_id and c.version > 0;
$$;

grant execute on function public.choreography_lesson(uuid) to anon, authenticated;
