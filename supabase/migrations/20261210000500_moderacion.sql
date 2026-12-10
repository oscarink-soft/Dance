-- Comunidad, parte 5: reportes y moderación.
--
-- Cualquier miembro reporta una coreografía o un comentario (una vez cada uno). Con 3 reportes
-- abiertos de personas distintas, se oculta sola hasta que moderación la revise.

create type public.report_reason as enum ('spam', 'offensive', 'copyright', 'wrong_steps', 'other');

create table public.reports (
  id bigint generated always as identity primary key,
  reporter_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  choreography_id uuid references public.choreographies (id) on delete cascade,
  comment_id bigint references public.comments (id) on delete cascade,
  reason public.report_reason not null,
  details text not null default '' check (char_length(details) <= 500),
  status text not null default 'open' check (status in ('open', 'dismissed', 'actioned')),
  created_at timestamptz not null default now(),
  resolved_at timestamptz,
  resolved_by uuid references public.profiles (id) on delete set null,
  constraint reports_one_target check (num_nonnulls(choreography_id, comment_id) = 1),
  constraint reports_once_per_choreography unique (reporter_id, choreography_id),
  constraint reports_once_per_comment unique (reporter_id, comment_id)
);

create index reports_open_choreography on public.reports (choreography_id) where status = 'open';
create index reports_open_comment on public.reports (comment_id) where status = 'open';
create index reports_reporter on public.reports (reporter_id, created_at desc);

alter table public.reports enable row level security;

revoke all on table public.reports from anon, authenticated;
grant select on table public.reports to authenticated;
grant insert (choreography_id, comment_id, reason, details) on table public.reports to authenticated;

create policy "ver los reportes propios; moderación ve todos"
  on public.reports for select to authenticated
  using (reporter_id = (select auth.uid()) or (select public.is_moderator()));

create policy "reportar"
  on public.reports for insert to authenticated
  with check (reporter_id = (select auth.uid()) and (select public.is_member()));

-- Lo que hizo moderación, para poder revisarlo después.
create table public.moderation_log (
  id bigint generated always as identity primary key,
  moderator_id uuid references public.profiles (id) on delete set null,
  action text not null check (action in ('hide', 'restore', 'ban', 'unban', 'auto_hide')),
  choreography_id uuid references public.choreographies (id) on delete set null,
  comment_id bigint references public.comments (id) on delete set null,
  profile_id uuid references public.profiles (id) on delete set null,
  reason text not null default '' check (char_length(reason) <= 300),
  created_at timestamptz not null default now()
);

alter table public.moderation_log enable row level security;

revoke all on table public.moderation_log from anon, authenticated;
grant select on table public.moderation_log to authenticated;

create policy "solo moderación ve el registro"
  on public.moderation_log for select to authenticated
  using ((select public.is_moderator()));

-- Antes de guardar un reporte: que se pueda ver, que no sea propio y no más de 20 al día.
create function public.check_report()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  owner uuid;
  visible boolean;
begin
  if new.choreography_id is not null then
    select c.author_id, c.status = 'published' into owner, visible
    from public.choreographies c where c.id = new.choreography_id;
  else
    select m.author_id, m.status = 'visible' and c.status = 'published' into owner, visible
    from public.comments m join public.choreographies c on c.id = m.choreography_id
    where m.id = new.comment_id;
  end if;
  if owner is null or not visible then
    raise exception 'Eso ya no está a la vista.' using errcode = 'P0002';
  end if;
  if owner = new.reporter_id then
    raise exception 'No puedes reportar tu propio contenido.' using errcode = 'P0001';
  end if;
  if (
    select count(*) from public.reports r
    where r.reporter_id = new.reporter_id and r.created_at > now() - interval '1 day'
  ) >= 20 then
    raise exception 'Enviaste muchos reportes hoy; moderación ya los está revisando.'
      using errcode = 'P0001', hint = 'rate_limit';
  end if;
  return new;
end;
$$;

create trigger reports_check
  before insert on public.reports
  for each row execute function public.check_report();

-- Tres reportes abiertos de personas distintas ocultan el contenido.
create function public.auto_hide_reported()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.choreography_id is not null then
    if (select count(*) from public.reports r where r.choreography_id = new.choreography_id and r.status = 'open') >= 3 then
      update public.choreographies
      set status = 'hidden', hidden_reason = 'Oculta por reportes de la comunidad; moderación la revisará.'
      where id = new.choreography_id and status = 'published';
      if found then
        insert into public.moderation_log (action, choreography_id, reason) values ('auto_hide', new.choreography_id, '3 reportes');
      end if;
    end if;
  else
    if (select count(*) from public.reports r where r.comment_id = new.comment_id and r.status = 'open') >= 3 then
      update public.comments set status = 'hidden' where id = new.comment_id and status = 'visible';
      if found then
        insert into public.moderation_log (action, comment_id, reason) values ('auto_hide', new.comment_id, '3 reportes');
      end if;
    end if;
  end if;
  return null;
end;
$$;

create trigger reports_auto_hide
  after insert on public.reports
  for each row execute function public.auto_hide_reported();

create function public.require_moderator()
returns void
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if not public.is_moderator() then
    raise exception 'Solo moderación puede hacer esto.' using errcode = '42501';
  end if;
end;
$$;

-- Ocultar (hide) o devolver a la vista (restore) una coreografía. Cierra sus reportes abiertos:
-- "actioned" si se oculta, "dismissed" si se devuelve.
create function public.moderate_choreography(p_id uuid, p_action text, p_reason text default '')
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.require_moderator();
  if p_action = 'hide' then
    update public.choreographies
    set status = 'hidden', hidden_reason = coalesce(nullif(btrim(p_reason), ''), 'Oculta por moderación.')
    where id = p_id and version > 0;
  elsif p_action = 'restore' then
    update public.choreographies set status = 'published', hidden_reason = null
    where id = p_id and version > 0;
  else
    raise exception 'Acción desconocida: %', p_action using errcode = '22023';
  end if;
  if not found then
    raise exception 'La coreografía no existe o nunca se publicó.' using errcode = 'P0002';
  end if;
  update public.reports
  set status = case when p_action = 'hide' then 'actioned' else 'dismissed' end,
      resolved_at = now(), resolved_by = auth.uid()
  where choreography_id = p_id and status = 'open';
  insert into public.moderation_log (moderator_id, action, choreography_id, reason)
  values (auth.uid(), p_action, p_id, coalesce(p_reason, ''));
end;
$$;

create function public.moderate_comment(p_id bigint, p_action text, p_reason text default '')
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.require_moderator();
  if p_action not in ('hide', 'restore') then
    raise exception 'Acción desconocida: %', p_action using errcode = '22023';
  end if;
  update public.comments
  set status = case when p_action = 'hide' then 'hidden' else 'visible' end
  where id = p_id;
  if not found then
    raise exception 'El comentario no existe.' using errcode = 'P0002';
  end if;
  update public.reports
  set status = case when p_action = 'hide' then 'actioned' else 'dismissed' end,
      resolved_at = now(), resolved_by = auth.uid()
  where comment_id = p_id and status = 'open';
  insert into public.moderation_log (moderator_id, action, comment_id, reason)
  values (auth.uid(), p_action, p_id, coalesce(p_reason, ''));
end;
$$;

-- Suspender una cuenta: no puede publicar, comentar, calificar ni reportar. Lo ya publicado queda
-- como está; moderación lo oculta aparte si hace falta.
create function public.set_banned(p_user uuid, p_banned boolean, p_reason text default '')
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.require_moderator();
  if p_user = auth.uid() then
    raise exception 'No puedes suspender tu propia cuenta.' using errcode = 'P0001';
  end if;
  update public.profiles
  set banned_at = case when p_banned then coalesce(banned_at, now()) end
  where id = p_user;
  if not found then
    raise exception 'La cuenta no existe.' using errcode = 'P0002';
  end if;
  insert into public.moderation_log (moderator_id, action, profile_id, reason)
  values (auth.uid(), case when p_banned then 'ban' else 'unban' end, p_user, coalesce(p_reason, ''));
end;
$$;

-- Cola de moderación: lo reportado con reportes abiertos, lo más reportado primero.
create view public.moderation_queue with (security_invoker = true) as
select
  r.choreography_id,
  r.comment_id,
  count(*) as open_reports,
  array_agg(distinct r.reason) as reasons,
  min(r.created_at) as first_reported_at,
  max(r.created_at) as last_reported_at
from public.reports r
where r.status = 'open'
group by r.choreography_id, r.comment_id;

revoke all on table public.moderation_queue from anon, authenticated;
grant select on table public.moderation_queue to authenticated;

revoke execute on function public.check_report() from public, anon, authenticated;
revoke execute on function public.auto_hide_reported() from public, anon, authenticated;
revoke execute on function public.require_moderator() from public, anon, authenticated;
revoke execute on function public.moderate_choreography(uuid, text, text) from public, anon;
revoke execute on function public.moderate_comment(bigint, text, text) from public, anon;
revoke execute on function public.set_banned(uuid, boolean, text) from public, anon;
grant execute on function public.moderate_choreography(uuid, text, text) to authenticated;
grant execute on function public.moderate_comment(bigint, text, text) to authenticated;
grant execute on function public.set_banned(uuid, boolean, text) to authenticated;
