-- Comunidad, parte 1: extensiones, perfiles y quién puede participar.
--
-- Convenciones de todas las migraciones:
-- - Cada tabla tiene RLS. Los permisos se dan columna por columna de forma explícita: no se
--   depende de los permisos por defecto de Supabase.
-- - Las funciones "security definer" fijan search_path = '' y nombran todo con su esquema.
-- - Los mensajes de error están en español: el sitio y la app los muestran tal cual.

create extension if not exists pg_trgm with schema extensions;
create extension if not exists unaccent with schema extensions;

create type public.user_role as enum ('user', 'moderator');

create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  username text not null unique check (username ~ '^[a-z0-9_]{3,24}$'),
  display_name text not null check (char_length(btrim(display_name)) between 1 and 50),
  bio text not null default '' check (char_length(bio) <= 280),
  role public.user_role not null default 'user',
  -- Aceptó las reglas y confirmó tener 13 años o más. Sin esto no puede publicar ni comentar.
  accepted_terms_at timestamptz,
  banned_at timestamptz,
  created_at timestamptz not null default now()
);

comment on table public.profiles is 'Perfil público de cada cuenta. Se crea solo al registrarse.';

alter table public.profiles enable row level security;

revoke all on table public.profiles from anon, authenticated;
grant select on table public.profiles to anon, authenticated;
grant update (username, display_name, bio) on table public.profiles to authenticated;

create policy "los perfiles son públicos"
  on public.profiles for select
  using (true);

create policy "cada quien edita su perfil"
  on public.profiles for update to authenticated
  using (id = (select auth.uid()))
  with check (id = (select auth.uid()));

-- Al registrarse: perfil con un usuario provisional (se puede cambiar) y el nombre de la cuenta
-- de Google si lo hay. Nunca se usa el correo: no debe verse en público.
create function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  name text := coalesce(
    nullif(btrim(new.raw_user_meta_data ->> 'full_name'), ''),
    nullif(btrim(new.raw_user_meta_data ->> 'name'), ''),
    'Bailarín'
  );
begin
  insert into public.profiles (id, username, display_name)
  values (new.id, 'u_' || substr(replace(new.id::text, '-', ''), 1, 10), left(name, 50));
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Puede participar: aceptó las reglas y no está suspendido.
create function public.is_member()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.accepted_terms_at is not null and p.banned_at is null
  );
$$;

create function public.is_moderator()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.role = 'moderator' and p.banned_at is null
  );
$$;

-- Acepta las reglas (y confirma la edad). Idempotente: conserva la primera fecha.
create function public.accept_terms()
returns void
language sql
security definer
set search_path = ''
as $$
  update public.profiles
  set accepted_terms_at = coalesce(accepted_terms_at, now())
  where id = auth.uid();
$$;

revoke execute on function public.handle_new_user() from public, anon, authenticated;
revoke execute on function public.accept_terms() from public, anon;
grant execute on function public.accept_terms() to authenticated;
grant execute on function public.is_member(), public.is_moderator() to anon, authenticated;

-- Funciones de uso general.

-- unaccent como función inmutable, para poder indexar textos sin acentos.
create function public.f_unaccent(value text)
returns text
language sql
immutable
parallel safe
strict
set search_path = ''
as $$
  select extensions.unaccent('extensions.unaccent'::regdictionary, value);
$$;

-- Búsqueda en español que ignora acentos: "basico" encuentra "Básico".
create text search configuration public.es_unaccent (copy = pg_catalog.spanish);
alter text search configuration public.es_unaccent
  alter mapping for hword, hword_part, word with extensions.unaccent, pg_catalog.spanish_stem;

create function public.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;
