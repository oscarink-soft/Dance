-- Ayudantes para las pruebas: crear personas y actuar como ellas. Se instalan una vez (sin
-- rollback) en el esquema "tests"; el resto de los archivos los usa.
create extension if not exists pgtap with schema extensions;

create schema if not exists tests;
grant usage on schema tests to anon, authenticated, service_role;

-- Crea una cuenta (como lo haría el registro) y, si [member], acepta las reglas.
create or replace function tests.create_user(name text, member boolean default true)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  created uuid := gen_random_uuid();
begin
  insert into auth.users (id, email, raw_user_meta_data)
  values (created, name || '@ejemplo.test', jsonb_build_object('full_name', name));
  if member then
    update public.profiles set accepted_terms_at = now() where id = created;
  end if;
  return created;
end;
$$;

create or replace function tests.make_moderator(person uuid)
returns void
language sql
security definer
set search_path = ''
as $$
  update public.profiles set role = 'moderator' where id = person;
$$;

-- Actúa como [person] desde la API (rol authenticated con su JWT). Volver con: reset role.
create or replace function tests.login_as(person uuid)
returns void
language plpgsql
as $$
begin
  perform set_config('request.jwt.claims', json_build_object('sub', person, 'role', 'authenticated')::text, true);
  perform set_config('role', 'authenticated', true);
end;
$$;

create or replace function tests.login_anon()
returns void
language plpgsql
as $$
begin
  perform set_config('request.jwt.claims', json_build_object('role', 'anon')::text, true);
  perform set_config('role', 'anon', true);
end;
$$;

-- Una canción registrada (como lo hace el servidor tras consultar oEmbed).
create or replace function tests.create_song(youtube text, title text default 'Canción de prueba')
returns bigint
language sql
security definer
set search_path = ''
as $$
  insert into public.songs (youtube_id, title, channel, meta_fetched_at)
  values (youtube, title, 'Canal de prueba', now())
  returning id;
$$;

-- Lección válida (la base de docs/fixtures/coreografia/validacion.json) con título y canción dados.
create or replace function tests.lesson(title text default 'Básico adelante y atrás', youtube text default 'Ab3_x-9KLm0')
returns jsonb
language sql
immutable
as $$
  select jsonb_build_object(
    'formatVersion', 2,
    'id', 'c-prueba',
    'style', 'salsa',
    'level', 'beginner',
    'title', jsonb_build_object('es', title),
    'description', jsonb_build_object('es', 'Adelante con el izquierdo en el 1, atrás con el derecho en el 5.'),
    'bpm', 180,
    'countsPerCycle', 8,
    'stepCounts', jsonb_build_array(1, 2, 3, 5, 6, 7),
    'floor', '{"start": {"left": [-8, 0], "right": [8, 0]}, "steps": [
      {"count": 1, "foot": "left", "to": [-8, 16]}, {"count": 2, "foot": "right"},
      {"count": 3, "foot": "left", "to": [-8, 0]}, {"count": 5, "foot": "right", "to": [8, -16]},
      {"count": 6, "foot": "left"}, {"count": 7, "foot": "right", "to": [8, 0]}]}'::jsonb,
    'song', jsonb_build_object(
      'youtube', youtube, 'startMs', 12000, 'endMs', 95000,
      'timing', '{"bpm": 180, "firstOneMs": 12340, "segments": [{"fromMs": 60000, "bpm": 182}]}'::jsonb
    )
  );
$$;

-- Crea y publica una coreografía de [author] (borrador + publicación del servidor).
create or replace function tests.publish(author uuid, lesson jsonb default tests.lesson())
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  created uuid;
begin
  if not exists (select 1 from public.songs where youtube_id = lesson #>> '{song,youtube}') then
    perform tests.create_song(lesson #>> '{song,youtube}');
  end if;
  insert into public.choreographies (author_id, draft) values (author, jsonb_build_object('title', lesson #>> '{title,es}'))
  returning id into created;
  perform public.apply_publication(created, author, lesson);
  return created;
end;
$$;

grant execute on all functions in schema tests to anon, authenticated, service_role;

select plan(1);
select pass('ayudantes instalados');
select * from finish();
