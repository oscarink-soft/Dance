-- Comunidad, parte 3: coreografías.
--
-- Cada coreografía tiene dos partes:
-- - draft: lo que la persona edita en el sitio, sin validar (puede estar a medias).
-- - Lo publicado (title, song_id, timing, floor, …): solo lo escribe apply_publication(), que
--   llama la Edge Function "publish" después de validar el borrador con las mismas reglas que la
--   app (docs/fixtures/coreografia/validacion.json). Así nadie publica algo que la app rechace.

create type public.choreography_status as enum ('draft', 'published', 'hidden');
create type public.lesson_level as enum ('beginner', 'intermediate', 'advanced');

-- Identificador corto para los enlaces (/c/7kq2m9xa): 10 caracteres sin 0, 1, i, l ni o.
create function public.new_short_id()
returns text
language sql
volatile
set search_path = ''
as $$
  select string_agg(substr('23456789abcdefghjkmnpqrstuvwxyz', get_byte(r.b, i) % 31 + 1, 1), '' order by i)
  from (select uuid_send(gen_random_uuid()) as b) as r,
       unnest(array[0, 1, 2, 3, 4, 5, 10, 11, 12, 13]) as i;
$$;

create table public.choreographies (
  id uuid primary key default gen_random_uuid(),
  short_id text not null unique default public.new_short_id(),
  author_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  -- "Usar estos pasos con otra canción": de dónde se copiaron los pasos (se da el crédito).
  forked_from uuid references public.choreographies (id) on delete set null,
  draft jsonb not null default '{}'::jsonb
    check (jsonb_typeof(draft) = 'object' and pg_column_size(draft) <= 65536),
  status public.choreography_status not null default 'draft',
  hidden_reason text check (char_length(hidden_reason) <= 300),

  -- Lo publicado.
  title text check (char_length(btrim(title)) between 3 and 80),
  description text check (char_length(description) <= 1000),
  style text check (style ~ '^[a-z]{2,20}$'),
  level public.lesson_level,
  song_id bigint references public.songs (id) on delete restrict,
  song_start_ms integer check (song_start_ms >= 0),
  song_end_ms integer,
  timing jsonb check (jsonb_typeof(timing -> 'bpm') = 'number' and jsonb_typeof(timing -> 'firstOneMs') = 'number'),
  bpm smallint check (bpm between 40 and 240),
  counts_per_cycle smallint check (counts_per_cycle between 1 and 16),
  step_counts smallint[],
  floor jsonb check (jsonb_typeof(floor -> 'start') = 'object' and jsonb_typeof(floor -> 'steps') = 'array'),
  version integer not null default 0,
  published_at timestamptz,

  -- Contadores que mantienen los disparadores.
  rating_count integer not null default 0,
  rating_sum integer not null default 0,
  -- Promedio bayesiano para "Mejor calificadas": como si cada coreografía empezara con 5 votos
  -- de 3.5 estrellas. Una con dos votos de 5 no gana a una con cincuenta de 4.6.
  rating_score numeric generated always as ((rating_sum + 17.5) / (rating_count + 5)) stored,
  difficulty_easy integer not null default 0,
  difficulty_medium integer not null default 0,
  difficulty_hard integer not null default 0,
  comment_count integer not null default 0,
  search_doc tsvector,

  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),

  constraint choreographies_publication_complete check (
    version = 0 or (
      title is not null and description is not null and style is not null and level is not null
      and song_id is not null and song_start_ms is not null and song_end_ms > song_start_ms
      and timing is not null and bpm is not null and counts_per_cycle is not null
      and step_counts is not null and floor is not null and published_at is not null
    )
  ),
  -- Solo lo que ya se publicó alguna vez puede estar publicado u oculto.
  constraint choreographies_status_needs_publication check (status = 'draft' or version > 0),
  constraint choreographies_not_self_fork check (forked_from <> id)
);

comment on table public.choreographies is 'Coreografías de la comunidad: pasos (floor) marcados sobre una canción de YouTube.';
comment on column public.choreographies.draft is 'Borrador del editor (sin validar): {title, description, style, level, song, countsPerCycle, stepCounts, floor}.';

create index choreographies_author on public.choreographies (author_id, updated_at desc);
create index choreographies_song on public.choreographies (song_id) where status = 'published';
create index choreographies_new on public.choreographies (published_at desc) where status = 'published';
create index choreographies_top on public.choreographies (rating_score desc) where status = 'published';
create index choreographies_forks on public.choreographies (forked_from) where forked_from is not null;
create index choreographies_search on public.choreographies using gin (search_doc);
create index choreographies_title_trgm on public.choreographies using gin (public.f_unaccent(lower(title)) extensions.gin_trgm_ops);

alter table public.choreographies enable row level security;

revoke all on table public.choreographies from anon, authenticated;
grant select on table public.choreographies to anon, authenticated;
grant insert (draft) on table public.choreographies to authenticated;
grant update (draft) on table public.choreographies to authenticated;
grant delete on table public.choreographies to authenticated;

create policy "publicadas para todos; lo demás, autor y moderación"
  on public.choreographies for select
  using (
    status = 'published'
    or author_id = (select auth.uid())
    or (select public.is_moderator())
  );

create policy "crear borradores"
  on public.choreographies for insert to authenticated
  with check (author_id = (select auth.uid()) and (select public.is_member()));

create policy "editar el borrador propio"
  on public.choreographies for update to authenticated
  using (author_id = (select auth.uid()) and (select public.is_member()))
  with check (author_id = (select auth.uid()));

create policy "borrar las propias"
  on public.choreographies for delete to authenticated
  using (author_id = (select auth.uid()));

create trigger choreographies_touch
  before update of draft on public.choreographies
  for each row execute function public.touch_updated_at();

-- Límite: 30 coreografías nuevas por día y por persona.
create function public.limit_new_choreographies()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if (
    select count(*) from public.choreographies c
    where c.author_id = new.author_id and c.created_at > now() - interval '1 day'
  ) >= 30 then
    raise exception 'Creaste muchas coreografías hoy; vuelve mañana.'
      using errcode = 'P0001', hint = 'rate_limit';
  end if;
  return new;
end;
$$;

create trigger choreographies_limit
  before insert on public.choreographies
  for each row execute function public.limit_new_choreographies();

-- Texto de búsqueda: título con más peso que la descripción, sin acentos.
create function public.choreography_search_doc()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.search_doc :=
    setweight(to_tsvector('public.es_unaccent', coalesce(new.title, '')), 'A')
    || setweight(to_tsvector('public.es_unaccent', coalesce(new.description, '')), 'B');
  return new;
end;
$$;

create trigger choreographies_search_doc
  before insert or update of title, description on public.choreographies
  for each row execute function public.choreography_search_doc();

-- Cuántas coreografías publicadas tiene cada canción.
create function public.count_song_choreographies()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.songs s
  set choreography_count = (
    select count(*) from public.choreographies c where c.song_id = s.id and c.status = 'published'
  )
  where s.id in (
    select old.song_id where tg_op in ('UPDATE', 'DELETE')
    union
    select new.song_id where tg_op in ('INSERT', 'UPDATE')
  );
  return null;
end;
$$;

create trigger choreographies_song_count
  after insert or delete or update of status, song_id on public.choreographies
  for each row execute function public.count_song_choreographies();

-- Publica la versión validada de una coreografía. Solo la llama el servidor (Edge Function
-- "publish"), después de validar [lesson] con las mismas reglas que la app. [lesson] es un
-- lesson.json de versión 2 sin instructor, con canción.
create function public.apply_publication(p_id uuid, p_author uuid, p_lesson jsonb)
returns public.choreographies
language plpgsql
security definer
set search_path = ''
as $$
declare
  current public.choreographies;
  song bigint;
  result public.choreographies;
begin
  select * into current from public.choreographies where id = p_id for update;
  if not found or current.author_id <> p_author then
    raise exception 'La coreografía no existe o no es tuya.' using errcode = 'P0002';
  end if;
  if current.status = 'hidden' then
    raise exception 'La coreografía está oculta mientras la revisa moderación.' using errcode = 'P0001';
  end if;
  if not exists (
    select 1 from public.profiles p
    where p.id = p_author and p.accepted_terms_at is not null and p.banned_at is null
  ) then
    raise exception 'Tu cuenta no puede publicar.' using errcode = 'P0001';
  end if;
  if p_lesson -> 'song' is null or p_lesson -> 'floor' is null then
    raise exception 'Para publicar hacen falta la canción y los pasos.' using errcode = 'P0001';
  end if;
  select s.id into song from public.songs s where s.youtube_id = p_lesson #>> '{song,youtube}';
  if song is null then
    raise exception 'La canción no está registrada.' using errcode = 'P0001';
  end if;

  update public.choreographies set
    title = btrim(coalesce(p_lesson #>> '{title,es}', (select value from jsonb_each_text(p_lesson -> 'title') limit 1))),
    description = coalesce(p_lesson #>> '{description,es}', ''),
    style = p_lesson ->> 'style',
    level = coalesce(p_lesson ->> 'level', 'beginner')::public.lesson_level,
    song_id = song,
    song_start_ms = coalesce((p_lesson #>> '{song,startMs}')::integer, 0),
    song_end_ms = (p_lesson #>> '{song,endMs}')::integer,
    timing = p_lesson #> '{song,timing}',
    bpm = (p_lesson ->> 'bpm')::smallint,
    counts_per_cycle = coalesce((p_lesson ->> 'countsPerCycle')::smallint, 8),
    step_counts = coalesce(
      (select array_agg(value::smallint order by ordinality) from jsonb_array_elements_text(p_lesson -> 'stepCounts') with ordinality),
      '{1,2,3,5,6,7}'
    ),
    floor = p_lesson -> 'floor',
    version = version + 1,
    status = 'published',
    published_at = coalesce(published_at, now()),
    updated_at = now()
  where id = p_id
  returning * into result;
  return result;
end;
$$;

-- El autor deja de mostrarla (vuelve a borrador). Una coreografía oculta por moderación no.
create function public.unpublish_choreography(p_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.choreographies
  set status = 'draft'
  where id = p_id and author_id = auth.uid() and status = 'published';
  if not found then
    raise exception 'Solo puedes dejar de publicar una coreografía tuya que esté publicada.' using errcode = 'P0001';
  end if;
end;
$$;

-- "Usar estos pasos con otra canción": copia los pasos publicados a un borrador propio, sin la
-- canción ni su tiempo, y guarda de dónde salieron.
create function public.fork_choreography(p_source uuid)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  source public.choreographies;
  created uuid;
begin
  if not public.is_member() then
    raise exception 'Acepta las reglas de la comunidad para crear coreografías.' using errcode = 'P0001';
  end if;
  select * into source from public.choreographies
  where id = p_source and (status = 'published' or author_id = auth.uid()) and version > 0;
  if not found then
    raise exception 'La coreografía no existe o no está publicada.' using errcode = 'P0002';
  end if;
  insert into public.choreographies (author_id, forked_from, draft)
  values (
    auth.uid(),
    source.id,
    jsonb_build_object(
      'title', source.title,
      'description', source.description,
      'style', source.style,
      'level', source.level,
      'countsPerCycle', source.counts_per_cycle,
      'stepCounts', to_jsonb(source.step_counts),
      'floor', source.floor
    )
  )
  returning id into created;
  return created;
end;
$$;

-- new_short_id() y auth.uid() son valores por defecto de columnas: quien inserta necesita ejecutarlas.
revoke execute on function public.new_short_id() from public, anon;
grant execute on function public.new_short_id() to authenticated;
revoke execute on function public.limit_new_choreographies() from public, anon, authenticated;
revoke execute on function public.choreography_search_doc() from public, anon, authenticated;
revoke execute on function public.count_song_choreographies() from public, anon, authenticated;
revoke execute on function public.apply_publication(uuid, uuid, jsonb) from public, anon, authenticated;
grant execute on function public.apply_publication(uuid, uuid, jsonb) to service_role;
revoke execute on function public.unpublish_choreography(uuid) from public, anon;
revoke execute on function public.fork_choreography(uuid) from public, anon;
grant execute on function public.unpublish_choreography(uuid), public.fork_choreography(uuid) to authenticated;
