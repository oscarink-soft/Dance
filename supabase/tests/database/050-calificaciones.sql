begin;
select plan(16);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.create_user('Ciro') as ciro \gset
select tests.create_user('Dora', member => false) as dora \gset
select tests.publish(:'ana') as choreo \gset

select tests.login_as(:'ana');
select throws_ok(format('insert into public.ratings (choreography_id, stars) values (%L, 5)', :'choreo'),
  'P0001', 'No puedes calificar tu propia coreografía.', 'nadie califica lo propio');
reset role;

select tests.login_as(:'beto');
insert into public.ratings (choreography_id, stars, difficulty) values (:'choreo', 5, 'easy');
select throws_ok(format('insert into public.ratings (choreography_id, stars) values (%L, 4)', :'choreo'),
  '23505', null, 'una calificación por persona');
select throws_ok(format('insert into public.ratings (choreography_id, stars) values (%L, 6)', :'choreo'),
  '23514', null, 'de 1 a 5 estrellas');
reset role;
select tests.login_as(:'ciro');
insert into public.ratings (choreography_id, stars, difficulty) values (:'choreo', 3, 'hard');
select is((select count(*) from public.ratings)::integer, 1, 'cada quien ve solo su calificación');
reset role;
select tests.login_as(:'dora');
select throws_ok(format('insert into public.ratings (choreography_id, stars) values (%L, 1)', :'choreo'),
  '42501', null, 'sin aceptar las reglas no califica');
reset role;

select is(
  (select row(rating_count, rating_sum, difficulty_easy, difficulty_medium, difficulty_hard)::text
   from public.choreographies where id = :'choreo'),
  row(2, 8, 1, 0, 1)::text,
  'suma estrellas y votos de dificultad'
);
select is(rating_avg, 4.00, 'promedio simple para mostrar') from public.choreography_cards where id = :'choreo';
select is(rating_score, (8 + 17.5) / (2 + 5), 'promedio bayesiano para ordenar') from public.choreographies where id = :'choreo';

select tests.login_as(:'beto');
update public.ratings set stars = 4, difficulty = 'medium' where choreography_id = :'choreo';
reset role;
select is(
  (select row(rating_count, rating_sum, difficulty_easy, difficulty_medium, difficulty_hard)::text
   from public.choreographies where id = :'choreo'),
  row(2, 7, 0, 1, 1)::text,
  'cambiar la calificación ajusta los totales'
);

select tests.login_as(:'ciro');
update public.ratings set stars = 1 where user_id = :'beto';
reset role;
select is(stars, 4::smallint, 'nadie cambia la calificación ajena') from public.ratings where user_id = :'beto';

select tests.login_as(:'ciro');
delete from public.ratings where choreography_id = :'choreo';
reset role;
select is(
  (select row(rating_count, rating_sum, difficulty_hard)::text from public.choreographies where id = :'choreo'),
  row(1, 4, 0)::text,
  'quitar la calificación la descuenta'
);

-- Un borrador no se califica.
select tests.login_as(:'ana');
insert into public.choreographies (draft) values ('{}') returning id as draft \gset
reset role;
select tests.login_as(:'beto');
select throws_ok(format('insert into public.ratings (choreography_id, stars) values (%L, 5)', :'draft'),
  'P0001', 'Solo se califican coreografías publicadas.', 'solo lo publicado se califica');
reset role;

-- Bayesiano: dos votos de 5 no ganan a cincuenta de 4.6.
select tests.publish(:'ana', tests.lesson('Pocos votos')) as few \gset
select tests.publish(:'ana', tests.lesson('Muchos votos')) as many \gset
update public.choreographies set rating_count = 2, rating_sum = 10 where id = :'few';
update public.choreographies set rating_count = 50, rating_sum = 230 where id = :'many';
select ok(
  (select rating_score from public.choreographies where id = :'many') > (select rating_score from public.choreographies where id = :'few'),
  'mejor calificadas premia muchas calificaciones buenas'
);
select is(
  (select title from public.search_choreographies(p_sort => 'top') limit 1),
  'Muchos votos',
  'y la búsqueda ordena por ese promedio'
);

-- Si la coreografía se oculta, la calificación ya no se puede cambiar.
update public.choreographies set status = 'hidden' where id = :'choreo';
select tests.login_as(:'beto');
select throws_ok(format('update public.ratings set stars = 1 where choreography_id = %L', :'choreo'),
  'P0001', null, 'oculta, no se califica');
reset role;
select is(stars, 4::smallint, 'y queda como estaba') from public.ratings where user_id = :'beto';

select * from finish();
rollback;
