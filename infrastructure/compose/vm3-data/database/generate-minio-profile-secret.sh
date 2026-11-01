#!/usr/bin/env bash
set -euo pipefail
umask 077
cd /opt/tutornet/vm3-data
[[ "$(id -u)" -eq 0 ]] || { echo 'Run with sudo' >&2; exit 1; }
mkdir -p secrets
chmod 700 secrets
if [[ ! -e secrets/minio_profile_access_key ]]; then
  printf 'tutornet_profile_dev' > secrets/minio_profile_access_key
fi
if [[ ! -e secrets/minio_profile_secret_key ]]; then
  openssl rand -hex 32 > secrets/minio_profile_secret_key
fi
chmod 600 secrets/minio_profile_access_key secrets/minio_profile_secret_key
echo MINIO_PROFILE_SECRETS_READY
