#!/usr/bin/env bash
set -euo pipefail
umask 077
cd /opt/tutornet/vm3-data
PROJECT="${COMPOSE_PROJECT:-just-vm3-data}"
compose() { docker compose -p "$PROJECT" --env-file .env "$@"; }
if [[ "$(id -u)" -ne 0 ]]; then echo 'Run with sudo' >&2; exit 1; fi
for service in identity profile skill; do
  role="${service}_user"
  db="${service}_db"
  password="$(cat "secrets/db_${service}_password")"
  echo "Checking through PgBouncer: $db / $role"
  printf '%s\n' "$password" | compose exec -T postgres sh -ec "
    IFS= read -r PGPASSWORD
    export PGPASSWORD
    exec psql -X -h pgbouncer -p 5432 -U '$role' -d '$db' -v ON_ERROR_STOP=1 -Atqc 'SELECT current_user, current_database();'
  "
done
# Deny a service's cross-db access; no business cross-db reads.
echo 'Checking denied cross-service connection identity_user -> profile_db'
if printf '%s\n' "$(cat secrets/db_identity_password)" |   compose exec -T postgres sh -ec '
    IFS= read -r PGPASSWORD; export PGPASSWORD
    exec psql -X -h pgbouncer -p 5432 -U identity_user -d profile_db -Atqc "SELECT 1;"
  ' >/dev/null 2>&1; then
  echo 'ERROR: cross-service DB access was unexpectedly accepted' >&2
  exit 1
fi
echo 'DATABASE_ISOLATION_OK'
