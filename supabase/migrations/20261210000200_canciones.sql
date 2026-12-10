-- Comunidad, parte 2: canciones de YouTube y recomendaciones.
--
-- Solo el servidor (Edge Function con la clave de servicio) registra canciones: antes comprueba
-- con oEmbed que el video existe y se puede insertar en otras páginas, y guarda su título y canal.
-- Las reglas de YouTube piden no guardar esos datos más de 30 días sin actualizarlos:
-- expire_song_metadata() los borra a los 30 días y el servidor los vuelve a pedir antes.

create table public.songs (
  id bigint generated always as identity primary key,
  youtube_id text not null unique check (youtube_id ~ '^[A-Za-z0-9_-]{11}$'),
  title text check (char_length(title) <= 200),
  channel text check (char_length(channel) <= 200),
  meta_fetched_at timestamptz,
  style text not null default 'salsa' check (style ~ '^[a-z]{2,20}$'),
  recommendation_count integer not null default 0,
  choreography_count integer not null default 0,
  added_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  -- Título y canal solo mientras la caché está vigente.
  constraint songs_meta_dated check (meta_fetched_at is not null or (title is null and channel is null))
);

comment on table public.songs is 'Videos de YouTube sobre los que se marcan coreografías. Título y canal: caché de oEmbed, máximo 30 días.';

create index songs_title_trgm on public.songs using gin (public.f_unaccent(lower(title)) extensions.gin_trgm_ops);
create index songs_recommended on public.songs (recommendation_count desc);

alter table public.songs enable row level security;

revoke all on table public.songs from anon, authenticated;
grant select on table public.songs to anon, authenticated;

create policy "las canciones son públicas"
  on public.songs for select
  using (true);

create table public.song_recommendations (
  song_id bigint not null references public.songs (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  note text not null default '' check (char_length(note) <= 280),
  created_at timestamptz not null default now(),
  primary key (song_id, user_id)
);

create index song_recommendations_user on public.song_recommendations (user_id);

alter table public.song_recommendations enable row level security;

revoke all on table public.song_recommendations from anon, authenticated;
grant select on table public.song_recommendations to anon, authenticated;
grant insert (song_id, note) on table public.song_recommendations to authenticated;
grant update (note) on table public.song_recommendations to authenticated;
grant delete on table public.song_recommendations to authenticated;

create policy "las recomendaciones son públicas"
  on public.song_recommendations for select
  using (true);

create policy "recomendar"
  on public.song_recommendations for insert to authenticated
  with check (user_id = (select auth.uid()) and (select public.is_member()));

create policy "editar la recomendación propia"
  on public.song_recommendations for update to authenticated
  using (user_id = (select auth.uid()) and (select public.is_member()))
  with check (user_id = (select auth.uid()));

create policy "quitar la recomendación propia"
  on public.song_recommendations for delete to authenticated
  using (user_id = (select auth.uid()));

create function public.count_song_recommendations()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    update public.songs set recommendation_count = recommendation_count + 1 where id = new.song_id;
  elsif tg_op = 'DELETE' then
    update public.songs set recommendation_count = recommendation_count - 1 where id = old.song_id;
  end if;
  return null;
end;
$$;

create trigger song_recommendations_count
  after insert or delete on public.song_recommendations
  for each row execute function public.count_song_recommendations();

-- Borra título y canal guardados hace más de 30 días. Devuelve cuántas canciones limpió.
create function public.expire_song_metadata()
returns integer
language sql
security definer
set search_path = ''
as $$
  with expired as (
    update public.songs
    set title = null, channel = null, meta_fetched_at = null
    where meta_fetched_at < now() - interval '30 days'
    returning 1
  )
  select count(*)::integer from expired;
$$;

revoke execute on function public.count_song_recommendations() from public, anon, authenticated;
revoke execute on function public.expire_song_metadata() from public, anon, authenticated;
grant execute on function public.expire_song_metadata() to service_role;

-- En Supabase, pg_cron limpia una vez al día. En un Postgres sin pg_cron (pruebas locales) se omite.
do $cron$
begin
  create extension if not exists pg_cron with schema pg_catalog;
  perform cron.schedule('expire-song-metadata', '17 4 * * *', 'select public.expire_song_metadata()');
exception when others then
  raise notice 'pg_cron no está disponible (%); expire_song_metadata() se programa aparte', sqlerrm;
end;
$cron$;
