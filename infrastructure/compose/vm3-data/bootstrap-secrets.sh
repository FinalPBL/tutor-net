#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
mkdir -p secrets
chmod 700 secrets
rand_secret() { openssl rand -base64 36 | tr -d '\n' | tr '/+' '_-'; }
for item in pg_password redis_password minio_password; do
  if [[ ! -e "secrets/${item}" ]]; then rand_secret > "secrets/${item}"; fi
  chmod 600 "secrets/${item}"
done
if [[ ! -e secrets/minio_user ]]; then printf 'just_minio_admin' > secrets/minio_user; fi
chmod 600 secrets/minio_user
if [[ ! -e .env ]]; then
  cp .env.example .env
  cluster_id="$(openssl rand -base64 16 | tr '/+' '_-' | tr -d '=\n')"
  sed -i "s/^KAFKA_CLUSTER_ID=.*/KAFKA_CLUSTER_ID=${cluster_id}/" .env
fi
chmod 600 .env
printf 'LOCAL_SECRETS_READY (contents withheld)\n'
