begin;
select plan(17);

select tests.create_user('Ana') as ana \gset
select tests.create_user('Beto') as beto \gset
select tests.create_user('Ciro') as ciro \gset
select tests.publish(:'ana') as choreo \gset

select tests.login_as(:'beto');
insert into public.comments (choreography_id, body, count_anchor) values (:'choreo', 'En el 5 se me va el peso', 5)
  returning id as first \gset
select is((select author_id from public.comments where id = :first), :'beto'::uuid, 'el comentario es de quien lo escribe');
select throws_ok(format('insert into public.comments (choreography_id, body, count_anchor) values (%L, %L, 9)', :'choreo', 'En el 9'),
  'P0001', 'El número de la cuenta va del 1 al 8.', 'el ancla va dentro de la cuenta');
select throws_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'choreo', '   '),
  '23514', null, 'sin comentarios vacíos');
reset role;

select tests.login_as(:'ana');
insert into public.comments (choreography_id, parent_id, body) values (:'choreo', :first, 'Deja el talón arriba')
  returning id as reply \gset
select throws_ok(
  format('insert into public.comments (choreography_id, parent_id, body) values (%L, %s, %L)', :'choreo', :reply, 'Gracias'),
  'P0001', 'Solo se puede responder a un comentario, no a una respuesta.', 'un solo nivel de respuestas'
);
reset role;

select tests.publish(:'ana', tests.lesson('Otra')) as other \gset
select tests.login_as(:'ciro');
select throws_ok(
  format('insert into public.comments (choreography_id, parent_id, body) values (%L, %s, %L)', :'other', :first, 'Fuera de lugar'),
  'P0001', 'La respuesta debe ir en la misma coreografía.', 'la respuesta va en la misma coreografía'
);
reset role;

select is(comment_count, 2, 'cuenta los comentarios visibles') from public.choreographies where id = :'choreo';

select tests.login_anon();
select is((select count(*) from public.comments where choreography_id = :'choreo')::integer, 2, 'los comentarios son públicos');
reset role;

-- Editar y borrar.
select tests.login_as(:'ciro');
update public.comments set body = 'Editado por otro' where id = :first;
reset role;
select is(body, 'En el 5 se me va el peso', 'nadie edita lo ajeno') from public.comments where id = :first;
select tests.login_as(:'beto');
update public.comments set body = 'En el 5 se me va el peso atrás' where id = :first;
reset role;
select isnt(edited_at, null, 'editar deja la marca de editado') from public.comments where id = :first;
select tests.login_as(:'beto');
select throws_ok(format('update public.comments set status = %L where id = %s', 'hidden', :first),
  '42501', null, 'el estado lo cambia moderación');
reset role;

-- Ocultos: solo su autor y moderación.
update public.comments set status = 'hidden' where id = :reply;
select tests.login_anon();
select is((select count(*) from public.comments where choreography_id = :'choreo')::integer, 1, 'lo oculto no se ve');
reset role;
select tests.login_as(:'ana');
select is((select count(*) from public.comments where choreography_id = :'choreo')::integer, 2, 'su autora sí lo ve');
reset role;
select is(comment_count, 1, 'y no cuenta') from public.choreographies where id = :'choreo';

-- Un borrador no se comenta y, si se deja de publicar, sus comentarios no se ven.
select tests.login_as(:'ana');
insert into public.choreographies (draft) values ('{}') returning id as draft \gset
reset role;
select tests.login_as(:'beto');
select throws_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'draft', 'Hola'),
  '42501', null, 'un borrador no se comenta');
reset role;
update public.choreographies set status = 'draft' where id = :'choreo';
select tests.login_anon();
select is((select count(*) from public.comments where choreography_id = :'choreo')::integer, 0, 'sin publicar, sin comentarios a la vista');
reset role;
update public.choreographies set status = 'published' where id = :'choreo';

-- Máximo 20 por hora.
insert into public.comments (choreography_id, author_id, body)
select :'other', :'ciro', 'Comentario ' || n from generate_series(1, 20) as n;
select tests.login_as(:'ciro');
select throws_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'other', 'Uno más'),
  'P0001', 'Escribiste muchos comentarios en la última hora; espera un poco.', 'máximo 20 comentarios por hora');
reset role;
update public.comments set created_at = now() - interval '61 minutes' where author_id = :'ciro';
select tests.login_as(:'ciro');
select lives_ok(format('insert into public.comments (choreography_id, body) values (%L, %L)', :'other', 'Una hora después'),
  'pasada la hora, puede seguir');
reset role;

select * from finish();
rollback;
