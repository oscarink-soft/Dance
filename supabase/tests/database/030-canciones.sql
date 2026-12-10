begin;
select plan(9);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.create_user('Ciro', member => false) as ciro \gset
select tests.create_song('Ab3_x-9KLm0', 'Canción uno') as song \gset

select throws_ok(
  $$insert into public.songs (youtube_id) values ('https://youtu.be/Ab3_x-9KLm0')$$,
  '23514', null, 'solo ids de YouTube, no enlaces'
);

select tests.login_as(:'ana');
select throws_ok(
  $$insert into public.songs (youtube_id) values ('Zz3_x-9KLm0')$$,
  '42501', null, 'una persona no registra canciones directamente'
);
insert into public.song_recommendations (song_id, note) values (:song, 'Ideal para el básico');
reset role;
select tests.login_as(:'beto');
insert into public.song_recommendations (song_id) values (:song);
select throws_ok(
  format('insert into public.song_recommendations (song_id) values (%s)', :song),
  '23505', null, 'una recomendación por persona'
);
reset role;

select is(recommendation_count, 2, 'cuenta las recomendaciones') from public.songs where id = :song;

select tests.login_as(:'ciro');
select throws_ok(
  format('insert into public.song_recommendations (song_id) values (%s)', :song),
  '42501', null, 'sin aceptar las reglas no recomienda'
);
reset role;

select tests.login_as(:'beto');
delete from public.song_recommendations where song_id = :song;
reset role;
select is(recommendation_count, 1, 'quitar la recomendación descuenta') from public.songs where id = :song;

-- Caché de YouTube: más de 30 días sin actualizar se borra.
update public.songs set meta_fetched_at = now() - interval '31 days' where id = :song;
select tests.create_song('Cc3_x-9KLm0', 'Reciente') as fresh \gset
set local role service_role;
select is(public.expire_song_metadata(), 1, 'limpia solo la caché vencida');
reset role;
select is(title, null, 'sin título ni canal tras 30 días') from public.songs where id = :song;
select is(title, 'Reciente', 'la reciente queda') from public.songs where id = :fresh;

select * from finish();
rollback;
