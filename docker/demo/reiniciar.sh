#!/usr/bin/env bash
# Mantiene la base de la demo: la crea, espera a que la API de demo la migre, la llena con
# scripts/demo.sh, guarda una plantilla y cada DEMO_REINICIO_HORAS la vuelve a copiar desde ella.
set -euo pipefail
: "${PGHOST:=db}" "${PGUSER:?}" "${PGPASSWORD:?}" "${DEMO_DB:=hack_demo}" "${DEMO_REINICIO_HORAS:=6}"
export PGHOST PGUSER PGPASSWORD
API=${API:-http://api-demo:8080}
PLANTILLA="${DEMO_DB}_plantilla"
sql() { psql -X -q -v ON_ERROR_STOP=1 -d postgres -tAc "$1"; }
existe() { [ "$(sql "SELECT 1 FROM pg_database WHERE datname = '$1'")" = 1 ]; }
aislar() {
  sql "ALTER DATABASE \"$1\" WITH ALLOW_CONNECTIONS false"
  sql "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '$1' AND pid <> pg_backend_pid()" > /dev/null
}

until pg_isready -q; do sleep 2; done
existe "$DEMO_DB" || sql "CREATE DATABASE \"$DEMO_DB\""
touch /tmp/lista

if ! existe "$PLANTILLA"; then
  until curl -fsS "$API/health/readiness" > /dev/null 2>&1; do sleep 5; done
  [ "$(curl -fsS "$API/actores")" = '[]' ] && API="$API" bash /demo/demo.sh
  aislar "$DEMO_DB"
  sql "CREATE DATABASE \"$PLANTILLA\" TEMPLATE \"$DEMO_DB\""
  sql "ALTER DATABASE \"$DEMO_DB\" WITH ALLOW_CONNECTIONS true"
  echo "plantilla de la demo guardada"
fi

while sleep "$((DEMO_REINICIO_HORAS * 3600))"; do
  aislar "$DEMO_DB"
  sql "DROP DATABASE \"$DEMO_DB\""
  sql "CREATE DATABASE \"$DEMO_DB\" TEMPLATE \"$PLANTILLA\""
  echo "demo reiniciada $(date -u +%FT%TZ)"
done
