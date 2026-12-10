-- Borrar la cuenta (lo hace el servidor con la API de administración de Supabase) borra todo lo
-- de esa persona y ajusta los totales de lo ajeno.
begin;
select plan(8);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.publish(:'ana') as ana_choreo \gset
select tests.publish(:'beto', tests.lesson('De Beto')) as beto_choreo \gset

select tests.login_as(:'beto');
insert into public.ratings (choreography_id, stars) values (:'ana_choreo', 5);
insert into public.comments (choreography_id, body) values (:'ana_choreo', 'Muy clara');
insert into public.song_recommendations (song_id) select id from public.songs limit 1;
select public.fork_choreography(:'ana_choreo') as beto_fork \gset
reset role;
select tests.login_as(:'ana');
insert into public.ratings (choreography_id, stars) values (:'beto_choreo', 4);
reset role;

delete from auth.users where id = :'beto';

select is((select count(*) from public.profiles where id = :'beto')::integer, 0, 'sin perfil');
select is((select count(*) from public.choreographies where author_id = :'beto')::integer, 0, 'sin sus coreografías');
select is((select count(*) from public.ratings where user_id = :'ana')::integer, 0, 'las calificaciones a lo suyo se van con ello');
select is(
  (select row(rating_count, rating_sum, comment_count)::text from public.choreographies where id = :'ana_choreo'),
  row(0, 0, 0)::text,
  'lo ajeno descuenta sus calificaciones y comentarios'
);
select is((select recommendation_count from public.songs limit 1), 0, 'y sus recomendaciones');
select is((select count(*) from public.choreographies where id = :'ana_choreo')::integer, 1, 'lo de otras personas queda');

delete from auth.users where id = :'ana';
select is((select count(*) from public.choreographies)::integer, 0, 'sin cuentas no queda nada');
select is((select choreography_count from public.songs limit 1), 0, 'la canción queda sin coreografías');

select * from finish();
rollback;
