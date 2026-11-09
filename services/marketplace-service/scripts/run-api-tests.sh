#!/usr/bin/env bash
# Black-box FR-06 API tests (Newman) against a running Identity, Mailpit and Marketplace.
#
#   scripts/run-api-tests.sh
#   ADMIN_EMAIL=... ADMIN_PASSWORD=... scripts/run-api-tests.sh
#   CREDENTIALS_FILE=../identity-service/.local/smoke-credentials.json scripts/run-api-tests.sh
#
# Needs Node.js (npx) and curl. Marketplace must run with SECURITY_MODE=JWT against that Identity.
# The admin account only assigns the TUTOR role to a test user; it is read at run time, never stored.
set -u
cd "$(dirname "$0")/.."

IDENTITY_URL=${IDENTITY_URL:-http://localhost:8081}
MARKETPLACE_URL=${MARKETPLACE_URL:-http://localhost:8082}
MAILPIT_URL=${MAILPIT_URL:-http://localhost:58025}
# Password for the throwaway users the run creates; Identity requires at least 15 characters.
TEST_PASSWORD=${TEST_PASSWORD:-tn-$(openssl rand -hex 12)}
CREDENTIALS_FILE=${CREDENTIALS_FILE:-}
COLLECTION=postman/marketplace-fr06.postman_collection.json
ENVIRONMENT=postman/local.postman_environment.json
OUT=target/api-tests

fail() { echo "ERROR: $*" >&2; exit 2; }

command -v npx >/dev/null || fail "Node.js is not installed (npx missing)"
command -v curl >/dev/null || fail "curl is missing"

if [ -z "${ADMIN_EMAIL:-}" ] && [ -n "$CREDENTIALS_FILE" ]; then
  [ -f "$CREDENTIALS_FILE" ] || fail "$CREDENTIALS_FILE not found"
  ADMIN_EMAIL=$(node -e 'console.log(require(process.argv[1]).admin.email)' "$CREDENTIALS_FILE")
  ADMIN_PASSWORD=$(node -e 'console.log(require(process.argv[1]).admin.password)' "$CREDENTIALS_FILE")
fi
[ -n "${ADMIN_EMAIL:-}" ] && [ -n "${ADMIN_PASSWORD:-}" ] ||
  fail "set ADMIN_EMAIL/ADMIN_PASSWORD or CREDENTIALS_FILE (identity-service scripts/smoke-local.py creates an admin)"
[ "$(printf %s "$TEST_PASSWORD" | wc -m | tr -d ' ')" -ge 15 ] || fail "TEST_PASSWORD needs at least 15 characters"

for url in "$IDENTITY_URL/actuator/health" "$MARKETPLACE_URL/actuator/health" "$MAILPIT_URL/api/v1/messages"; do
  curl -fsS -m 5 -o /dev/null "$url" || fail "cannot reach $url (is the service running?)"
done

mkdir -p "$OUT"
LOG="$OUT/marketplace-fr06-$(date +%Y%m%d-%H%M%S).log"
echo "Running FR-06 API tests, log: $LOG"
# Per request 30 s, per script 90 s, whole run 15 min; perl alarm also stops a hung npx download.
perl -e 'alarm shift; exec @ARGV or die "cannot run $ARGV[0]\n"' 1200 \
  npx -y newman@6 run "$COLLECTION" -e "$ENVIRONMENT" \
  --env-var "identityUrl=$IDENTITY_URL" --env-var "marketplaceUrl=$MARKETPLACE_URL" \
  --env-var "mailpitUrl=$MAILPIT_URL" --env-var "testPassword=$TEST_PASSWORD" \
  --env-var "adminEmail=$ADMIN_EMAIL" --env-var "adminPassword=$ADMIN_PASSWORD" \
  --timeout-request 30000 --timeout-script 90000 --timeout 900000 \
  --reporters cli,junit --reporter-junit-export "$OUT/marketplace-fr06-junit.xml" --color off \
  > "$LOG" 2>&1
STATUS=$?
[ $STATUS -eq 142 ] && echo "Stopped after 20 minutes." | tee -a "$LOG"

echo "                           executed   failed"
grep -E "│ +(requests|assertions) " "$LOG" || tail -n 20 "$LOG"
echo "Full log: $LOG   JUnit report: $OUT/marketplace-fr06-junit.xml"
exit $STATUS
