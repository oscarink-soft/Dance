-- Comunidad, parte 4: calificaciones y comentarios.

create type public.difficulty_vote as enum ('easy', 'medium', 'hard');

-- Una calificación por persona y coreografía: estrellas (1–5) y, si quiere, qué tan difícil le
-- pareció. Nadie califica lo propio.
create table public.ratings (
  choreography_id uuid not null references public.choreographies (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  stars smallint not null check (stars between 1 and 5),
  difficulty public.difficulty_vote,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (choreography_id, user_id)
);

create index ratings_user on public.ratings (user_id);

alter table public.ratings enable row level security;

revoke all on table public.ratings from anon, authenticated;
grant select on table public.ratings to authenticated;
grant insert (choreography_id, stars, difficulty) on table public.ratings to authenticated;
grant update (stars, difficulty) on table public.ratings to authenticated;
grant delete on table public.ratings to authenticated;

-- Cada quien ve su propia calificación; en público solo se muestran los totales.
create policy "ver la calificación propia"
  on public.ratings for select to authenticated
  using (user_id = (select auth.uid()));

create policy "calificar una coreografía publicada de otra persona"
  on public.ratings for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and (select public.is_member())
    and exists (
      select 1 from public.choreographies c
      where c.id = choreography_id and c.status = 'published' and c.author_id <> (select auth.uid())
    )
  );

create policy "cambiar la calificación propia"
  on public.ratings for update to authenticated
  using (user_id = (select auth.uid()) and (select public.is_member()))
  with check (user_id = (select auth.uid()));

create policy "quitar la calificación propia"
  on public.ratings for delete to authenticated
  using (user_id = (select auth.uid()));

-- Mensajes claros antes de que la regla de seguridad rechace sin explicar.
create function public.check_rating()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  target public.choreographies;
begin
  select * into target from public.choreographies where id = new.choreography_id;
  if target.author_id = new.user_id then
    raise exception 'No puedes calificar tu propia coreografía.' using errcode = 'P0001';
  end if;
  if target.status is distinct from 'published' then
    raise exception 'Solo se califican coreografías publicadas.' using errcode = 'P0001';
  end if;
  if tg_op = 'UPDATE' then
    new.updated_at := now();
  end if;
  return new;
end;
$$;

create trigger ratings_check
  before insert or update on public.ratings
  for each row execute function public.check_rating();

create function public.aggregate_ratings()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op in ('UPDATE', 'DELETE') then
    update public.choreographies set
      rating_count = rating_count - 1,
      rating_sum = rating_sum - old.stars,
      difficulty_easy = difficulty_easy - (old.difficulty is not distinct from 'easy')::integer,
      difficulty_medium = difficulty_medium - (old.difficulty is not distinct from 'medium')::integer,
      difficulty_hard = difficulty_hard - (old.difficulty is not distinct from 'hard')::integer
    where id = old.choreography_id;
  end if;
  if tg_op in ('INSERT', 'UPDATE') then
    update public.choreographies set
      rating_count = rating_count + 1,
      rating_sum = rating_sum + new.stars,
      difficulty_easy = difficulty_easy + (new.difficulty is not distinct from 'easy')::integer,
      difficulty_medium = difficulty_medium + (new.difficulty is not distinct from 'medium')::integer,
      difficulty_hard = difficulty_hard + (new.difficulty is not distinct from 'hard')::integer
    where id = new.choreography_id;
  end if;
  return null;
end;
$$;

create trigger ratings_aggregate
  after insert or update or delete on public.ratings
  for each row execute function public.aggregate_ratings();

-- Comentarios: texto, opcionalmente anclado a un número de la cuenta ("en el 5 …"), y un solo
-- nivel de respuestas.
create table public.comments (
  id bigint generated always as identity primary key,
  choreography_id uuid not null references public.choreographies (id) on delete cascade,
  author_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  parent_id bigint references public.comments (id) on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 1000),
  count_anchor smallint check (count_anchor between 1 and 16),
  status text not null default 'visible' check (status in ('visible', 'hidden')),
  created_at timestamptz not null default now(),
  edited_at timestamptz
);

create index comments_choreography on public.comments (choreography_id, created_at);
create index comments_author on public.comments (author_id, created_at desc);
create index comments_parent on public.comments (parent_id) where parent_id is not null;

alter table public.comments enable row level security;

revoke all on table public.comments from anon, authenticated;
grant select on table public.comments to anon, authenticated;
grant insert (choreography_id, parent_id, body, count_anchor) on table public.comments to authenticated;
grant update (body, count_anchor) on table public.comments to authenticated;
grant delete on table public.comments to authenticated;

create policy "comentarios visibles de coreografías publicadas"
  on public.comments for select
  using (
    (
      status = 'visible'
      and exists (select 1 from public.choreographies c where c.id = choreography_id and c.status = 'published')
    )
    or author_id = (select auth.uid())
    or (select public.is_moderator())
  );

create policy "comentar una coreografía publicada"
  on public.comments for insert to authenticated
  with check (
    author_id = (select auth.uid())
    and (select public.is_member())
    and exists (select 1 from public.choreographies c where c.id = choreography_id and c.status = 'published')
  );

create policy "editar el comentario propio"
  on public.comments for update to authenticated
  using (author_id = (select auth.uid()) and (select public.is_member()))
  with check (author_id = (select auth.uid()));

create policy "borrar el comentario propio"
  on public.comments for delete to authenticated
  using (author_id = (select auth.uid()));

-- Respuestas de un solo nivel, ancla dentro de la cuenta y máximo 20 comentarios por hora.
create function public.check_comment()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  parent public.comments;
  counts smallint;
begin
  if tg_op = 'INSERT' then
    if new.parent_id is not null then
      select * into parent from public.comments where id = new.parent_id;
      if parent.choreography_id is distinct from new.choreography_id then
        raise exception 'La respuesta debe ir en la misma coreografía.' using errcode = 'P0001';
      end if;
      if parent.parent_id is not null then
        raise exception 'Solo se puede responder a un comentario, no a una respuesta.' using errcode = 'P0001';
      end if;
    end if;
    if (
      select count(*) from public.comments c
      where c.author_id = new.author_id and c.created_at > now() - interval '1 hour'
    ) >= 20 then
      raise exception 'Escribiste muchos comentarios en la última hora; espera un poco.'
        using errcode = 'P0001', hint = 'rate_limit';
    end if;
  elsif new.body is distinct from old.body or new.count_anchor is distinct from old.count_anchor then
    new.edited_at := now();
  end if;
  if new.count_anchor is not null then
    select c.counts_per_cycle into counts from public.choreographies c where c.id = new.choreography_id;
    if new.count_anchor > coalesce(counts, 8) then
      raise exception 'El número de la cuenta va del 1 al %.', coalesce(counts, 8) using errcode = 'P0001';
    end if;
  end if;
  return new;
end;
$$;

create trigger comments_check
  before insert or update on public.comments
  for each row execute function public.check_comment();

-- Cuántos comentarios visibles tiene cada coreografía.
create function public.count_comments()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.choreographies c
  set comment_count = (
    select count(*) from public.comments m where m.choreography_id = c.id and m.status = 'visible'
  )
  where c.id in (
    select old.choreography_id where tg_op in ('UPDATE', 'DELETE')
    union
    select new.choreography_id where tg_op in ('INSERT', 'UPDATE')
  );
  return null;
end;
$$;

create trigger comments_count
  after insert or delete or update of status on public.comments
  for each row execute function public.count_comments();

revoke execute on function public.check_rating() from public, anon, authenticated;
revoke execute on function public.aggregate_ratings() from public, anon, authenticated;
revoke execute on function public.check_comment() from public, anon, authenticated;
revoke execute on function public.count_comments() from public, anon, authenticated;
