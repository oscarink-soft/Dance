begin;
select plan(20);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.create_user('Ciro') as ciro \gset
select tests.create_user('Dora') as dora \gset
select tests.create_user('Eva') as eva \gset
select tests.make_moderator(:'eva');
select tests.publish(:'ana') as choreo \gset

select tests.login_as(:'ana');
select throws_ok(format('insert into public.reports (choreography_id, reason) values (%L, %L)', :'choreo', 'spam'),
  'P0001', 'No puedes reportar tu propio contenido.', 'nadie reporta lo propio');
reset role;

select tests.login_as(:'beto');
insert into public.reports (choreography_id, reason, details) values (:'choreo', 'wrong_steps', 'El 5 va atrás, no adelante');
select throws_ok(format('insert into public.reports (choreography_id, reason) values (%L, %L)', :'choreo', 'spam'),
  '23505', null, 'un reporte por persona');
select is((select count(*) from public.reports)::integer, 1, 'cada quien ve sus reportes');
reset role;
select tests.login_as(:'ciro');
insert into public.reports (choreography_id, reason) values (:'choreo', 'spam');
select is((select count(*) from public.reports)::integer, 1, 'y no los de otras personas');
reset role;

select is(status::text, 'published', 'con dos reportes sigue publicada') from public.choreographies where id = :'choreo';
select tests.login_as(:'dora');
insert into public.reports (choreography_id, reason) values (:'choreo', 'offensive');
reset role;
select is(status::text, 'hidden', 'al tercero se oculta sola') from public.choreographies where id = :'choreo';
select is(action, 'auto_hide', 'y queda registrado') from public.moderation_log where choreography_id = :'choreo';

select tests.login_anon();
select is((select count(*) from public.choreographies)::integer, 0, 'oculta, nadie la ve');
reset role;
select tests.login_as(:'ana');
select is((select hidden_reason from public.choreographies where id = :'choreo'),
  'Oculta por reportes de la comunidad; moderación la revisará.', 'su autora ve por qué');
reset role;
set local role service_role;
select throws_ok(format('select public.apply_publication(%L, %L, tests.lesson())', :'choreo', :'ana'),
  'P0001', 'La coreografía está oculta mientras la revisa moderación.', 'publicarla otra vez no la saca de revisión');
reset role;
select tests.login_as(:'ana');
select throws_ok(format('select public.unpublish_choreography(%L)', :'choreo'), 'P0001', null,
  'ni dejarla de publicar para volver a publicarla');
reset role;

-- Moderación.
select tests.login_as(:'beto');
select throws_ok(format('select public.moderate_choreography(%L, %L)', :'choreo', 'restore'),
  '42501', 'Solo moderación puede hacer esto.', 'solo moderación revisa');
reset role;
select tests.login_as(:'eva');
select is((select open_reports from public.moderation_queue where choreography_id = :'choreo')::integer, 3,
  'la cola de moderación muestra los reportes abiertos');
select public.moderate_choreography(:'choreo', 'restore', 'Los pasos están bien');
reset role;
select is(status::text, 'published', 'moderación la devuelve a la vista') from public.choreographies where id = :'choreo';
select is(
  (select array_agg(distinct status) from public.reports where choreography_id = :'choreo'),
  array['dismissed'],
  'y descarta sus reportes'
);
select is((select count(*) from public.moderation_queue)::integer, 0, 'la cola queda vacía');

-- Comentarios.
select tests.login_as(:'ana');
insert into public.comments (choreography_id, body) values (:'choreo', 'Gracias por probarla') returning id as comment \gset
reset role;
select tests.login_as(:'eva');
select public.moderate_comment(:comment, 'hide', 'Fuera de tema');
reset role;
select is(status, 'hidden', 'moderación oculta comentarios') from public.comments where id = :comment;

-- Suspender.
select tests.login_as(:'eva');
select throws_ok(format('select public.set_banned(%L, true)', :'eva'), 'P0001', null, 'nadie se suspende a sí mismo');
select public.set_banned(:'beto', true, 'Spam');
reset role;
select tests.login_as(:'beto');
select throws_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'choreo', 'Hola'),
  '42501', null, 'una cuenta suspendida no comenta');
reset role;
select tests.login_as(:'eva');
select public.set_banned(:'beto', false);
reset role;
select tests.login_as(:'beto');
select lives_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'choreo', 'Hola'),
  'al quitar la suspensión, vuelve a participar');
reset role;

select * from finish();
rollback;
