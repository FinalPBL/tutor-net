#!/usr/bin/env bash
set -euo pipefail
cd /opt/tutornet/vm3-data
PROJECT="${COMPOSE_PROJECT:-just-vm3-data}"
if [[ "$(id -u)" -ne 0 ]]; then echo 'Run with sudo' >&2; exit 1; fi
# Run mc INSIDE the already healthy custom image, with credentials from secrets.
docker compose -p "$PROJECT" --profile objectstore --env-file .env exec -T minio sh -ec '
  set -eu
  ROOT_USER="$(cat /run/secrets/minio_user)"
  ROOT_PASSWORD="$(cat /run/secrets/minio_password)"
  PROFILE_USER="$(cat /run/secrets/minio_profile_access_key)"
  PROFILE_PASSWORD="$(cat /run/secrets/minio_profile_secret_key)"
  mc alias set tutorlocal http://127.0.0.1:9000 "$ROOT_USER" "$ROOT_PASSWORD" >/dev/null
  mc mb --ignore-existing tutorlocal/profile-assets
  if ! mc admin user info tutorlocal "$PROFILE_USER" >/dev/null 2>&1; then
    mc admin user add tutorlocal "$PROFILE_USER" "$PROFILE_PASSWORD" >/dev/null
  fi
  if ! mc admin policy info tutorlocal profile-service-policy >/dev/null 2>&1; then
    mc admin policy create tutorlocal profile-service-policy /config/profile-policy.json >/dev/null
  fi
  mc admin policy attach tutorlocal profile-service-policy --user "$PROFILE_USER" >/dev/null
  mc ls tutorlocal/profile-assets
  echo MINIO_PROFILE_BOOTSTRAP_OK
'
