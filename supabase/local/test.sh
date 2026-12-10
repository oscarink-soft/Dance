#!/usr/bin/env bash
# Prueba las migraciones en un Postgres temporal, sin Docker ni la CLI de Supabase:
#   1. crea un clúster vacío en una carpeta temporal,
#   2. aplica local/supabase-stub.sql (lo mínimo de Supabase) y las migraciones en orden,
#   3. corre las pruebas pgTAP de tests/database con pg_prove,
#   4. borra el clúster.
#
# Requiere PostgreSQL 15 o más nuevo con las extensiones pg_trgm, unaccent y pgtap, y pg_prove.
# En Ubuntu: apt-get install postgresql postgresql-16-pgtap libtap-parser-sourcehandler-pgtap-perl
#
# Con un proyecto de Supabase real, las mismas pruebas corren con: supabase test db
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
root="$(dirname "$here")"
tests="$root/tests/database"
bin="${PG_BIN:-$(ls -d /usr/lib/postgresql/*/bin 2>/dev/null | sort -V | tail -1)}"
port="${PG_PORT:-54329}"
work="$(mktemp -d)"
data="$work/data"

as_postgres() {
  if [ "$(id -u)" = "0" ]; then runuser -u postgres -- "$@"; else "$@"; fi
}

cleanup() {
  as_postgres "$bin/pg_ctl" -D "$data" -m immediate stop >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

if [ "$(id -u)" = "0" ]; then chown postgres "$work"; fi
as_postgres "$bin/initdb" -D "$data" -U postgres --auth=trust --encoding=UTF8 --locale=C.UTF-8 >/dev/null
as_postgres "$bin/pg_ctl" -D "$data" -o "-p $port -k $work -c listen_addresses=''" -l "$work/log" -w start >/dev/null

export PGHOST="$work" PGPORT="$port" PGUSER=postgres PGDATABASE=postgres
psql_quiet() { psql -X -q -v ON_ERROR_STOP=1 "$@"; }

psql_quiet -c 'alter database postgres set search_path = "$user", public, extensions'
psql_quiet -f "$here/supabase-stub.sql"
for migration in "$root"/migrations/*.sql; do
  echo "Migración: $(basename "$migration")"
  psql_quiet -f "$migration"
done
psql_quiet -c 'create extension if not exists pgtap with schema extensions'

# Sin argumentos, todas las pruebas; con argumentos, los ayudantes y los archivos dados.
if [ "$#" -gt 0 ]; then
  pg_prove "$tests/000-ayudantes.sql" "$@"
else
  pg_prove --ext .sql -r "$tests"
fi
