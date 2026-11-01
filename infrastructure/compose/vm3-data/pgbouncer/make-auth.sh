#!/bin/sh
set -eu
umask 077
mkdir -p /auth
: > /auth/userlist.txt

write_user() {
  key="$1"; user="$2"
  password="$(cat "/run/secrets/$key")"
  case "$user$password" in *'"'* | *'\'* ) echo 'Unsupported credential character' >&2; exit 1;; esac
  printf '"%s" "%s"\n' "$user" "$password" >> /auth/userlist.txt
}

write_user pg_password "${POSTGRES_USER:?}"
write_user db_identity_password identity_user
write_user db_profile_password profile_user
write_user db_skill_password skill_user
chgrp 1001 /auth /auth/userlist.txt
chmod 0750 /auth
chmod 0640 /auth/userlist.txt
