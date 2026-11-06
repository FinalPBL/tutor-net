#!/usr/bin/env bash
set -Eeuo pipefail
trap 'echo "Image smoke failed at line $LINENO" >&2' ERR
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
image="${1:?Usage: smoke-image.sh IMAGE}"
suffix="$(python3 -c 'import uuid; print(uuid.uuid4().hex[:12])')"
network="search-ci-$suffix"
database="search-ci-db-$suffix"
application="search-ci-app-$suffix"
password="$(python3 -c 'import secrets; print(secrets.token_hex(24))')"
mkdir -p target/container-smoke

cleanup() {
  status=$?
  trap - EXIT
  docker logs "$application" > target/container-smoke/application.log 2>&1 || true
  docker logs "$database" > target/container-smoke/database.log 2>&1 || true
  if (( status != 0 )); then
    cat target/container-smoke/application.log >&2
    cat target/container-smoke/database.log >&2
  fi
  docker rm -f "$application" "$database" > /dev/null 2>&1 || true
  docker network rm "$network" > /dev/null 2>&1 || true
  exit "$status"
}
trap cleanup EXIT

image_user="$(docker image inspect "$image" --format '{{.Config.User}}')"
echo "Image runtime user: $image_user"
[[ "$image_user" == '65532:65532' ]]
docker network create "$network" > /dev/null
docker run -d --name "$database" --network "$network" --network-alias database \
  -e POSTGRES_DB=search_ci -e POSTGRES_USER=search_ci -e POSTGRES_PASSWORD="$password" \
  --tmpfs /var/lib/postgresql postgres:18-alpine > /dev/null
for attempt in {1..60}; do
  # The initialization-only PostgreSQL server accepts Unix sockets before the
  # final TCP listener starts. Wait for the listener the application will use.
  if docker exec "$database" pg_isready -h 127.0.0.1 -U search_ci -d search_ci > /dev/null 2>&1; then break; fi
  sleep 1
done
docker exec "$database" pg_isready -h 127.0.0.1 -U search_ci -d search_ci > /dev/null
docker run -d --name "$application" --network "$network" \
  --read-only --tmpfs /tmp:rw,noexec,nosuid,size=128m --cap-drop ALL \
  --security-opt no-new-privileges --memory 512m -p 127.0.0.1::8080 \
  -e DB_URL=jdbc:postgresql://database:5432/search_ci \
  -e DB_USERNAME=search_ci -e DB_PASSWORD="$password" "$image" > /dev/null
address="$(docker port "$application" 8080/tcp)"
python3 - "$address" <<'PY'
import json, sys, time, urllib.error, urllib.request
base = 'http://' + sys.argv[1]
for attempt in range(90):
    try:
        with urllib.request.urlopen(base + '/actuator/health', timeout=2) as response:
            if json.load(response)['status'] == 'UP':
                break
    except (OSError, ValueError):
        pass
    time.sleep(1)
else:
    raise SystemExit('Packaged Search image did not become healthy')
try:
    urllib.request.urlopen(base + '/api/v1/search/tutors', timeout=5)
except urllib.error.HTTPError as error:
    assert error.code in (401, 403), error.code
else:
    raise SystemExit('DENY_ALL default must reject unauthenticated search')
print('Image smoke passed: non-root, read-only filesystem, real PostgreSQL, health UP, DENY_ALL.')
PY
docker stop --time 30 "$application" > /dev/null
exit_code="$(docker inspect "$application" --format '{{.State.ExitCode}}')"
[[ "$exit_code" == 0 || "$exit_code" == 143 ]]
