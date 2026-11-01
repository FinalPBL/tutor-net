#!/bin/sh
set -eu

: "${VM3_REDIS_HOST_IP:?}"
: "${REDIS_PORT:?}"
PASSWORD="$(cat /run/secrets/redis_password)"

# One Redis host with distinct ports. Query existing Sentinel state on restart
# so the previously promoted primary remains authoritative after container restart.
MASTER_HOST=""
MASTER_PORT=""
for SP in 26379 26380 26381; do
  REPLY="$(REDISCLI_AUTH="$PASSWORD" redis-cli -h 127.0.0.1 -p "$SP" --raw \
    SENTINEL get-master-addr-by-name tutornet-master 2>/dev/null || true)"
  set -- $REPLY
  if [ "$#" -eq 2 ]; then
    case "$2" in 6379|6380|6381) MASTER_HOST="$1"; MASTER_PORT="$2"; break;; esac
  fi
done

if [ -z "$MASTER_HOST" ]; then
  # Only for initial empty DEV bootstrap. Never use as a substitute for
  # Sentinel consensus during failover or for production writes.
  MASTER_HOST="$VM3_REDIS_HOST_IP"
  MASTER_PORT=6379
fi

umask 077
mkdir -p /run/just-redis
CONF=/run/just-redis/redis.conf
cat > "$CONF" <<EOF
bind 127.0.0.1 $VM3_REDIS_HOST_IP
protected-mode yes
port $REDIS_PORT
dir /data
requirepass $PASSWORD
masterauth $PASSWORD
replica-announce-ip $VM3_REDIS_HOST_IP
replica-announce-port $REDIS_PORT
replica-read-only yes
appendonly yes
appendfsync everysec
save 900 1
save 300 10
save 60 10000
rdbcompression yes
rdbchecksum yes
maxmemory 160mb
maxmemory-policy noeviction
EOF

if [ "$MASTER_HOST" != "$VM3_REDIS_HOST_IP" ] || [ "$MASTER_PORT" != "$REDIS_PORT" ]; then
  printf 'replicaof %s %s\n' "$MASTER_HOST" "$MASTER_PORT" >> "$CONF"
fi
chmod 600 "$CONF"
exec redis-server "$CONF"
