#!/bin/sh
set -eu
: "${VM3_REDIS_HOST_IP:?}"
: "${SENTINEL_PORT:?}"
PASSWORD="$(cat /run/secrets/redis_password)"
CONF=/data/sentinel.conf
# Sentinel rewrites its config during failover; preserve this named volume.
if [ ! -s "$CONF" ]; then
  umask 077
  cat > "$CONF" <<EOF
bind 127.0.0.1 $VM3_REDIS_HOST_IP
protected-mode yes
port $SENTINEL_PORT
dir /data
requirepass $PASSWORD
sentinel monitor tutornet-master $VM3_REDIS_HOST_IP 6379 2
sentinel auth-pass tutornet-master $PASSWORD
sentinel announce-ip $VM3_REDIS_HOST_IP
sentinel announce-port $SENTINEL_PORT
sentinel down-after-milliseconds tutornet-master 10000
sentinel failover-timeout tutornet-master 60000
sentinel parallel-syncs tutornet-master 1
EOF
  chmod 600 "$CONF"
fi
exec redis-server "$CONF" --sentinel
