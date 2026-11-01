#!/usr/bin/env bash
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
  echo "ERROR: Run with sudo"
  exit 1
fi

cd /opt/tutornet/vm3-data

PROJECT="$(docker compose --env-file .env config --format json |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["name"])')"

if [ "$PROJECT" != "just-vm3-data" ]; then
  echo "ERROR: Unexpected Compose project: $PROJECT"
  exit 1
fi

SUFFIXES=(
  redis_replica_1_data
  redis_replica_2_data
  redis_sentinel_0_data
  redis_sentinel_1_data
  redis_sentinel_2_data
)

echo "===== VERIFY EXISTING VOLUMES ====="
for suffix in "${SUFFIXES[@]}"; do
  docker volume inspect "${PROJECT}_${suffix}" >/dev/null
  echo "FOUND ${PROJECT}_${suffix}"
done

echo "===== STOP FAILED CONTAINERS ====="
docker compose --env-file .env stop \
  redis-1 redis-2 \
  sentinel-0 sentinel-1 sentinel-2

echo "===== REPAIR VOLUME OWNERSHIP ====="
for suffix in "${SUFFIXES[@]}"; do
  volume="${PROJECT}_${suffix}"
  echo "Repairing $volume"

  docker run --rm \
    --network none \
    --user 0:0 \
    --mount "type=volume,source=${volume},target=/data" \
    --entrypoint /bin/sh \
    redis:7.4.11-alpine -ec '
      uid="$(id -u redis)"
      gid="$(id -g redis)"
      chown -R "$uid:$gid" /data
      chmod 700 /data
      stat -c "owner=%u:%g mode=%a path=%n" /data
    '
done

echo "===== START REPLICAS ====="
docker compose --env-file .env \
  up -d --no-deps redis-1 redis-2

sleep 5

echo "===== START SENTINELS ====="
docker compose --env-file .env \
  up -d --no-deps \
  sentinel-0 sentinel-1 sentinel-2

sleep 10

echo "===== STATUS ====="
docker compose --env-file .env ps -a