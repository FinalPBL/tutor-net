#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Run only from the approved protected SSM/Postgres runtime. Never enable xtrace.
# Required protected environment (values must never be committed or printed):
#   POSTGRES_HOST, POSTGRES_USER, POSTGRES_PASSWORD
#   SCHEDULING_USER_PASSWORD, SUBSCRIPTION_USER_PASSWORD
# Select services with BOOTSTRAP_SERVICES (space-separated):
#   scheduling subscription social-graph
# The default selects only Scheduling and Subscription.
# Canonical SocialGraph infrastructure mapping: social_graph_db,
# social_graph_user, and social-graph-service-runtime:DB_PASSWORD.

fail() {
  printf 'BLOCKED: %s\n' "$1" >&2
  exit 2
}

: "${POSTGRES_HOST:?BLOCKED: missing protected POSTGRES_HOST}"
: "${POSTGRES_USER:?BLOCKED: missing protected POSTGRES_USER}"
: "${POSTGRES_PASSWORD:?BLOCKED: missing protected POSTGRES_PASSWORD}"
PGPORT="${PGPORT:-5432}"
PGSSLMODE="${PGSSLMODE:-verify-full}"
export PGPORT PGSSLMODE
BOOTSTRAP_SERVICES="${BOOTSTRAP_SERVICES:-scheduling subscription}"

for service in $BOOTSTRAP_SERVICES; do
  case "$service" in
    scheduling) : "${SCHEDULING_USER_PASSWORD:?BLOCKED: missing protected SCHEDULING_USER_PASSWORD}" ;;
    subscription) : "${SUBSCRIPTION_USER_PASSWORD:?BLOCKED: missing protected SUBSCRIPTION_USER_PASSWORD}" ;;
    social-graph)
      : "${SOCIAL_GRAPH_DB_NAME:?BLOCKED: missing protected SOCIAL_GRAPH_DB_NAME}"
      : "${SOCIAL_GRAPH_DB_USER:?BLOCKED: missing protected SOCIAL_GRAPH_DB_USER}"
      : "${SOCIAL_GRAPH_USER_PASSWORD:?BLOCKED: missing protected SOCIAL_GRAPH_USER_PASSWORD}"
      : "${SOCIAL_GRAPH_RUNTIME_SECRET_KEY:?BLOCKED: missing protected SOCIAL_GRAPH_RUNTIME_SECRET_KEY}"
      ;;
    *) fail "unknown service selection ${service}; use scheduling, subscription, or social-graph" ;;
  esac
done

psql_admin() {
  PGPASSWORD="$POSTGRES_PASSWORD" psql \
    --host="$POSTGRES_HOST" --port="$PGPORT" --username="$POSTGRES_USER" \
    --dbname=postgres -v ON_ERROR_STOP=1 "$@"
}

bootstrap_one() {
  local db="$1" role="$2" password_env="$3" runtime_key="$4"
  local role_exists db_exists owner
  [[ -n "${!password_env:-}" ]] || fail "missing protected ${password_env} for ${role}/${db} (${runtime_key})"

  role_exists="$(psql_admin -Atq -c "SELECT 1 FROM pg_roles WHERE rolname = '$role'")"
  db_exists="$(psql_admin -Atq -c "SELECT 1 FROM pg_database WHERE datname = '$db'")"

  if [[ "$db_exists" == 1 ]]; then
    owner="$(psql_admin -Atq -c "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = '$db'")"
    [[ "$owner" == "$role" ]] || fail "existing database ${db} is owned by ${owner}, not ${role}; refusing ownership or data changes"
    [[ "$role_exists" == 1 ]] || fail "existing database ${db} has no matching role ${role}; refusing to alter ownership"
    return 0
  fi

  if [[ "$role_exists" != 1 ]]; then
    DB_ROLE_PASSWORD="${!password_env}" PGPASSWORD="$POSTGRES_PASSWORD" psql \
      --host="$POSTGRES_HOST" --port="$PGPORT" --username="$POSTGRES_USER" \
      --dbname=postgres --set=role="$role" <<'SQL'
\getenv pw DB_ROLE_PASSWORD
\o /dev/null
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'role', :'pw')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'role');
\gexec
\o
SQL
  fi

  psql_admin --set=db="$db" --set=role="$role" <<'SQL'
\o /dev/null
SELECT format('CREATE DATABASE %I OWNER %I', :'db', :'role')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'db');
\gexec
\o
SQL
}

for service in $BOOTSTRAP_SERVICES; do
  case "$service" in
    scheduling) bootstrap_one scheduling_db scheduling_user SCHEDULING_USER_PASSWORD scheduling-service-runtime:DB_PASSWORD ;;
    subscription) bootstrap_one subscription_db subscription_user SUBSCRIPTION_USER_PASSWORD subscription-service-runtime:DB_PASSWORD ;;
    social-graph) bootstrap_one "$SOCIAL_GRAPH_DB_NAME" "$SOCIAL_GRAPH_DB_USER" SOCIAL_GRAPH_USER_PASSWORD "$SOCIAL_GRAPH_RUNTIME_SECRET_KEY" ;;
  esac
done

printf 'OK: verified/created requested service databases and roles; no existing password or ownership was changed\n'
