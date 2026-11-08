#!/usr/bin/env bash
set -euo pipefail
umask 077
service_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
key_dir="${1:-$service_root/.local/keys}"
if [[ -e "$key_dir/private.pem" || -e "$key_dir/public.pem" ]]; then
  echo 'Key files already exist; refusing to replace active signing keys.' >&2
  exit 1
fi
mkdir -p -- "$key_dir"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$key_dir/private.pem"
openssl pkey -in "$key_dir/private.pem" -pubout -out "$key_dir/public.pem"
printf 'Local signing keys created in %s\n' "$key_dir"
