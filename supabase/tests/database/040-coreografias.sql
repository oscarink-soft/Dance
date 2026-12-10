begin;
select plan(31);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.create_user('Ciro', member => false) as ciro \gset
select tests.create_song('Ab3_x-9KLm0') as song \gset

-- Borradores.
select tests.login_as(:'ana');
insert into public.choreographies (draft) values ('{"title": "Mi básico"}') returning id as draft \gset
reset role;
select is(author_id, :'ana'::uuid, 'el borrador es de quien lo crea') from public.choreographies where id = :'draft';
select is(status::text, 'draft', 'empieza como borrador') from public.choreographies where id = :'draft';
select matches(short_id, '^[2-9a-hjkmnp-z]{10}$', 'id corto para el enlace') from public.choreographies where id = :'draft';

select tests.login_as(:'ciro');
select throws_ok($$insert into public.choreographies (draft) values ('{}')$$, '42501', null,
  'sin aceptar las reglas no se crean coreografías');
reset role;

select tests.login_anon();
select is((select count(*) from public.choreographies)::integer, 0, 'sin sesión no se ven borradores');
reset role;
select tests.login_as(:'beto');
select is((select count(*) from public.choreographies)::integer, 0, 'ni los de otra persona');
update public.choreographies set draft = '{"title": "Hackeado"}' where id = :'draft';
reset role;
select is(draft ->> 'title', 'Mi básico', 'nadie más edita el borrador') from public.choreographies where id = :'draft';

select tests.login_as(:'ana');
update public.choreographies set draft = '{"title": "Mi básico lateral"}' where id = :'draft';
select is((select draft ->> 'title' from public.choreographies where id = :'draft'), 'Mi básico lateral', 'su autora sí');
select throws_ok(format('update public.choreographies set status = %L where id = %L', 'published', :'draft'),
  '42501', null, 'publicar no es cambiar el estado');
select throws_ok(format('update public.choreographies set title = %L where id = %L', 'Otro', :'draft'),
  '42501', null, 'lo publicado no se edita directo');
select throws_ok(format('update public.choreographies set author_id = %L where id = %L', :'beto', :'draft'),
  '42501', null, 'ni se cambia el autor');
reset role;

-- Publicar (lo hace el servidor después de validar).
set local role service_role;
select throws_ok(format('select public.apply_publication(%L, %L, tests.lesson())', :'draft', :'beto'),
  'P0002', null, 'solo se publica a nombre del autor');
select throws_ok(format('select public.apply_publication(%L, %L, tests.lesson(youtube => %L))', :'draft', :'ana', 'Zz3_x-9KLm0'),
  'P0001', 'La canción no está registrada.', 'la canción debe estar registrada');
select lives_ok(format('select public.apply_publication(%L, %L, tests.lesson())', :'draft', :'ana'), 'publica');
reset role;

select is(
  (select row(status::text, version, title, bpm, song_id, song_start_ms, song_end_ms, step_counts)::text
   from public.choreographies where id = :'draft'),
  row('published', 1, 'Básico adelante y atrás', 180, :song::bigint, 12000, 95000, '{1,2,3,5,6,7}'::smallint[])::text,
  'guarda la versión validada'
);
select is(choreography_count, 1, 'la canción cuenta la coreografía') from public.songs where id = :song;
select is(draft ->> 'title', 'Mi básico lateral', 'el borrador sigue aparte') from public.choreographies where id = :'draft';

select tests.login_anon();
select is((select count(*) from public.choreographies where id = :'draft')::integer, 1, 'publicada, la ve cualquiera');
reset role;

select published_at as first_published from public.choreographies where id = :'draft' \gset
set local role service_role;
select public.apply_publication(:'draft', :'ana', tests.lesson('Básico, versión 2'));
reset role;
select is(
  (select row(version, title, published_at)::text from public.choreographies where id = :'draft'),
  row(2, 'Básico, versión 2', :'first_published'::timestamptz)::text,
  'publicar otra vez sube la versión y conserva la fecha'
);

-- El lesson.json que descarga la app.
select is(
  public.choreography_lesson(:'draft') - 'community' - 'id',
  tests.lesson('Básico, versión 2') - 'id',
  'la app recibe la misma lección que se validó'
);
select is(
  public.choreography_lesson(:'draft') -> 'community' ->> 'version',
  '2',
  'con la versión, para saber si hay cambios'
);

-- Dejar de publicar.
select tests.login_as(:'beto');
select throws_ok(format('select public.unpublish_choreography(%L)', :'draft'), 'P0001', null,
  'solo su autora la deja de publicar');
reset role;
select tests.login_as(:'ana');
select public.unpublish_choreography(:'draft');
reset role;
select tests.login_anon();
select is((select count(*) from public.choreographies)::integer, 0, 'sin publicar, ya no se ve');
reset role;
select is(choreography_count, 0, 'y la canción la descuenta') from public.songs where id = :song;

-- Usar estos pasos con otra canción.
select tests.login_as(:'beto');
select throws_ok(format('select public.fork_choreography(%L)', :'draft'), 'P0002', null,
  'no se copian los pasos de algo sin publicar');
reset role;
set local role service_role;
select public.apply_publication(:'draft', :'ana', tests.lesson());
reset role;
select tests.login_as(:'beto');
select public.fork_choreography(:'draft') as fork \gset
reset role;
select is(
  (select row(author_id, forked_from, status::text, draft -> 'floor' = (tests.lesson() -> 'floor'), draft ? 'song')::text
   from public.choreographies where id = :'fork'),
  row(:'beto'::uuid, :'draft'::uuid, 'draft', true, false)::text,
  'copia los pasos a un borrador propio, sin la canción, con el crédito'
);

-- Borrar.
select tests.login_as(:'beto');
delete from public.choreographies where id = :'draft';
reset role;
select is((select count(*) from public.choreographies where id = :'draft')::integer, 1, 'nadie borra lo ajeno');
select tests.login_as(:'beto');
delete from public.choreographies where id = :'fork';
reset role;
select is((select count(*) from public.choreographies where id = :'fork')::integer, 0, 'lo propio sí');
select is((select count(*) from public.choreographies where forked_from is not null)::integer, 0, 'sin copias huérfanas');

-- Límite diario.
insert into public.choreographies (author_id) select :'beto' from generate_series(1, 30);
select tests.login_as(:'beto');
select throws_ok($$insert into public.choreographies (draft) values ('{}')$$, 'P0001',
  'Creaste muchas coreografías hoy; vuelve mañana.', 'máximo 30 coreografías nuevas por día');
reset role;

select is(
  (select count(*) from public.choreographies where author_id = :'ana' and status = 'published')::integer,
  1,
  'queda publicada la de Ana'
);

select * from finish();
rollback;
