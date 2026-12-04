#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Run only from the approved protected SSM/Postgres runtime. Never enable xtrace.
# Required protected environment (values must never be committed or printed):
#   POSTGRES_HOST, POSTGRES_USER, POSTGRES_PASSWORD
#   SCHEDULING_USER_PASSWORD, SUBSCRIPTION_USER_PASSWORD
# Social Graph is intentionally fail-closed until its service source publishes
# DB_URL, DB_USERNAME, DB_PASSWORD, and its runtime Secret key name.

fail() {
  printf 'BLOCKED: %s\n' "$1" >&2
  exit 2
}

: "${POSTGRES_HOST:?BLOCKED: missing protected POSTGRES_HOST}"
: "${POSTGRES_USER:?BLOCKED: missing protected POSTGRES_USER}"
: "${POSTGRES_PASSWORD:?BLOCKED: missing protected POSTGRES_PASSWORD}"
: "${SCHEDULING_USER_PASSWORD:?BLOCKED: missing protected SCHEDULING_USER_PASSWORD}"
: "${SUBSCRIPTION_USER_PASSWORD:?BLOCKED: missing protected SUBSCRIPTION_USER_PASSWORD}"

if [[ -z "${SOCIAL_GRAPH_DB_NAME:-}" || -z "${SOCIAL_GRAPH_DB_USER:-}" || -z "${SOCIAL_GRAPH_USER_PASSWORD:-}" || -z "${SOCIAL_GRAPH_RUNTIME_SECRET_KEY:-}" ]]; then
  fail 'SocialGraph has no instantiated source contract for DB_URL/DB_USERNAME/DB_PASSWORD/Secret key; no database changes made'
fi

PGPORT="${PGPORT:-5432}"
PGSSLMODE="${PGSSLMODE:-verify-full}"
export PGPORT PGSSLMODE

psql_admin() {
  PGPASSWORD="$POSTGRES_PASSWORD" psql \
    --host="$POSTGRES_HOST" --port="$PGPORT" --username="$POSTGRES_USER" \
    --dbname=postgres "$@"
}

bootstrap_one() {
  local db="$1" role="$2" password_env="$3" runtime_key="$4"
  local role_exists db_exists owner
  [[ -n "${!password_env:-}" ]] || fail "missing protected ${password_env} for ${role}/${db} (${runtime_key})"

  role_exists="$(psql_admin -Atq --set=role="$role" -c "SELECT 1 FROM pg_roles WHERE rolname = :'role'")"
  db_exists="$(psql_admin -Atq --set=db="$db" -c "SELECT 1 FROM pg_database WHERE datname = :'db'")"

  if [[ "$db_exists" == 1 ]]; then
    owner="$(psql_admin -Atq --set=db="$db" -c "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = :'db'")"
    [[ "$owner" == "$role" ]] || fail "existing database ${db} is owned by ${owner}, not ${role}; refusing ownership or data changes"
    [[ "$role_exists" == 1 ]] || fail "existing database ${db} has no matching role ${role}; refusing to alter ownership"
    return 0
  fi

  if [[ "$role_exists" != 1 ]]; then
    DB_ROLE_PASSWORD="${!password_env}" PGPASSWORD="$POSTGRES_PASSWORD" psql \
      --host="$POSTGRES_HOST" --port="$PGPORT" --username="$POSTGRES_USER" \
      --dbname=postgres --set=role="$role" <<'SQL'
\getenv pw DB_ROLE_PASSWORD
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'role', :'pw')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'role') \gexec
SQL
  fi

  psql_admin --set=db="$db" --set=role="$role" <<'SQL'
SELECT format('CREATE DATABASE %I OWNER %I', :'db', :'role')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'db') \gexec
SQL
}

bootstrap_one scheduling_db scheduling_user SCHEDULING_USER_PASSWORD scheduling-service-runtime:DB_PASSWORD
bootstrap_one subscription_db subscription_user SUBSCRIPTION_USER_PASSWORD subscription-service-runtime:DB_PASSWORD
bootstrap_one "$SOCIAL_GRAPH_DB_NAME" "$SOCIAL_GRAPH_DB_USER" SOCIAL_GRAPH_USER_PASSWORD "$SOCIAL_GRAPH_RUNTIME_SECRET_KEY"

printf 'OK: verified/created requested service databases and roles; no existing password or ownership was changed\n'
