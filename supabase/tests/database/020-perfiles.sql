begin;
select plan(13);

select tests.create_user('Ana López') as ana \gset
select tests.create_user('Beto', member => false) as beto \gset

select matches(username, '^u_[0-9a-f]{10}$', 'el usuario provisional no usa el correo')
from public.profiles where id = :'ana';
select is(display_name, 'Ana López', 'el nombre viene de la cuenta de Google')
from public.profiles where id = :'ana';
select hasnt_column('public', 'profiles', 'email', 'el perfil no guarda el correo');

insert into auth.users (email) values ('sin-nombre@ejemplo.test');
select is(display_name, 'Bailarín', 'sin nombre, uno genérico')
from public.profiles p join auth.users u on u.id = p.id where u.email = 'sin-nombre@ejemplo.test';

select tests.login_anon();
select is((select count(*) from public.profiles)::integer, 3, 'los perfiles son públicos');
reset role;

select tests.login_as(:'ana');
update public.profiles set display_name = 'Ana L.', bio = 'Salsa en línea' where id = :'ana';
update public.profiles set display_name = 'Hackeado' where id = :'beto';
reset role;
select is(display_name, 'Ana L.', 'cada quien edita su perfil') from public.profiles where id = :'ana';
select is(display_name, 'Beto', 'pero no el de otra persona') from public.profiles where id = :'beto';

select tests.login_as(:'ana');
select throws_ok(
  format('update public.profiles set role = %L where id = %L', 'moderator', :'ana'),
  '42501', null, 'nadie se nombra moderador'
);
select throws_ok(
  format('update public.profiles set banned_at = null, accepted_terms_at = now() where id = %L', :'ana'),
  '42501', null, 'ni se quita una suspensión'
);
select throws_ok(
  format('update public.profiles set username = %L where id = %L', 'Ana Lopez!', :'ana'),
  '23514', null, 'el usuario solo lleva minúsculas, números y _'
);
reset role;

select tests.login_as(:'beto');
select ok(not public.is_member(), 'sin aceptar las reglas no participa');
select public.accept_terms();
select ok(public.is_member(), 'al aceptarlas, sí');
reset role;

select tests.login_anon();
select throws_ok('select public.accept_terms()', '42501', null, 'sin sesión no se aceptan reglas');
reset role;

select * from finish();
rollback;
