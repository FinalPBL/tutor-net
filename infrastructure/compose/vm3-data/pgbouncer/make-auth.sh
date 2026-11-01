#!/bin/sh
set -eu
umask 077
user="${POSTGRES_USER:?POSTGRES_USER is required}"
password="$(cat /run/secrets/pg_password)"
case "$user" in *'"'*) echo 'Unsupported quote in PostgreSQL user' >&2; exit 1;; esac
case "$password" in *'"'*) echo 'Unsupported quote in password' >&2; exit 1;; esac
mkdir -p /auth
printf '"%s" "%s"\n' "$user" "$password" > /auth/userlist.txt
chgrp 1001 /auth /auth/userlist.txt
chmod 0750 /auth
chmod 0640 /auth/userlist.txt
