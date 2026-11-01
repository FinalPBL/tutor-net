#!/usr/bin/env bash
set -euo pipefail
umask 077
cd /opt/tutornet/vm3-data
PROJECT="${COMPOSE_PROJECT:-just-vm3-data}"
compose() { docker compose -p "$PROJECT" --env-file .env "$@"; }
if [[ "$(id -u)" -ne 0 ]]; then echo 'Run with sudo' >&2; exit 1; fi

# Phase 2 only: empty/new DEV databases. NEVER migrate or overwrite VM2 data here.
for service in identity profile skill; do
  secret="secrets/db_${service}_password"
  if [[ ! -e "$secret" ]]; then
    openssl rand -hex 32 > "$secret"
  fi
  chmod 600 "$secret"
  password="$(cat "$secret")"
  if ! [[ "$password" =~ ^[a-f0-9]{64}$ ]]; then
    echo "ERROR: $secret must be a 64-character hex secret" >&2
    exit 1
  fi
  role="${service}_user"
  db="${service}_db"
  # psql \gexec executes the SELECT-generated DDL only when absent.
  # Roles and DBs are NOT overwritten on subsequent runs.
  {
    printf "SELECT format('CREATE ROLE %%I LOGIN PASSWORD %%L', '%s', '%s') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '%s')\n\\gexec\n" "$role" "$password" "$role"
    printf "SELECT format('CREATE DATABASE %%I OWNER %%I', '%s', '%s') WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = '%s')\n\\gexec\n" "$db" "$role" "$db"
    printf "REVOKE CONNECT ON DATABASE %s FROM PUBLIC;\n" "$db"
  } | compose exec -T postgres sh -ec 'exec psql -X -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 -q'
  echo "DATABASE_READY $db owner=$role"
done
