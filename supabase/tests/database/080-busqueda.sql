begin;
select plan(12);

select tests.create_user('Ana') as ana \gset
select tests.create_song('Ab3_x-9KLm0', 'Vivir la salsa') as song_a \gset
select tests.create_song('Bb3_x-9KLm0', 'Noche de rumba') as song_b \gset

select tests.publish(:'ana', tests.lesson('Básico lateral', 'Ab3_x-9KLm0')) as lateral \gset
select tests.publish(:'ana', tests.lesson('Vuelta a la derecha', 'Bb3_x-9KLm0')) as turn \gset
select tests.publish(:'ana', tests.lesson('Cumbia sencilla', 'Bb3_x-9KLm0')) as cumbia \gset
update public.choreographies set style = 'cumbia', level = 'intermediate', bpm = 100 where id = :'cumbia';
select tests.login_as(:'ana');
insert into public.choreographies (draft) values ('{"title": "Básico secreto"}');
reset role;

select tests.login_anon();
select set_eq($$select title from public.search_choreographies('basico')$$, array['Básico lateral'],
  'sin acentos encuentra con acentos (y no los borradores)');
select set_eq($$select title from public.search_choreographies('BÁSICOS')$$, array['Básico lateral'],
  'sin importar mayúsculas ni plural');
select set_eq($$select title from public.search_choreographies('basco lateral')$$, array['Básico lateral'],
  'tolera errores de escritura');
select set_eq($$select title from public.search_choreographies('rumba')$$, array['Vuelta a la derecha', 'Cumbia sencilla'],
  'busca también en el título de la canción');
select set_eq($$select title from public.search_choreographies(p_style => 'cumbia')$$, array['Cumbia sencilla'],
  'filtra por estilo');
select set_eq($$select title from public.search_choreographies(p_level => 'intermediate')$$, array['Cumbia sencilla'],
  'filtra por nivel');
select set_eq($$select title from public.search_choreographies(p_bpm_min => 150, p_bpm_max => 200)$$,
  array['Básico lateral', 'Vuelta a la derecha'], 'filtra por bpm');
select set_eq(format('select title from public.search_choreographies(p_song_id => %s)', :song_a), array['Básico lateral'],
  'filtra por canción');
select is((select count(*) from public.search_choreographies(p_limit => 500))::integer, 3, 'como mucho 50 por página');
select is((select count(*) from public.search_choreographies(p_limit => 2, p_offset => 2))::integer, 1, 'pagina');
reset role;

update public.choreographies set published_at = now() + interval '1 hour' where id = :'turn';
select tests.login_anon();
select is((select title from public.search_choreographies(p_sort => 'new') limit 1), 'Vuelta a la derecha', 'las más nuevas primero');
select is(
  (select author_username from public.choreography_cards where id = :'lateral'),
  (select username from public.profiles where id = :'ana'),
  'la tarjeta trae al autor'
);
reset role;

select * from finish();
rollback;
