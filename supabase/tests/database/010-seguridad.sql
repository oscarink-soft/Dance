-- Reglas generales: RLS en todas las tablas, nada se escribe sin sesión y las funciones con
-- privilegios fijan su search_path.
begin;
select plan(7);

select is(
  (select array_agg(c.relname::text order by c.relname) from pg_class c
   join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public' and c.relkind = 'r' and not c.relrowsecurity),
  null,
  'todas las tablas de public tienen RLS'
);

select is(
  (select array_agg(p.proname::text order by p.proname) from pg_proc p
   join pg_namespace n on n.oid = p.pronamespace
   where n.nspname = 'public' and p.prosecdef
     and not exists (select 1 from unnest(p.proconfig) cfg where cfg like 'search_path=%')),
  null,
  'las funciones security definer fijan search_path'
);

select is(
  (select array_agg(distinct t.table_name::text order by t.table_name::text)
   from information_schema.role_table_grants t
   where t.table_schema = 'public' and t.grantee = 'anon' and t.privilege_type <> 'SELECT'),
  null,
  'anon solo puede leer'
);

select is(
  (select array_agg(distinct t.table_name::text order by t.table_name::text)
   from information_schema.role_column_grants t
   where t.table_schema = 'public' and t.grantee = 'anon' and t.privilege_type <> 'SELECT'),
  null,
  'anon no tiene permisos de escritura por columna'
);

-- Lo que solo hace el servidor.
select ok(not has_function_privilege('authenticated', 'public.apply_publication(uuid, uuid, jsonb)', 'execute'),
  'solo el servidor publica');
select ok(not has_function_privilege('authenticated', 'public.expire_song_metadata()', 'execute'),
  'solo el servidor limpia la caché de canciones');
select ok(not has_table_privilege('authenticated', 'public.songs', 'insert'),
  'solo el servidor registra canciones');

select * from finish();
rollback;
