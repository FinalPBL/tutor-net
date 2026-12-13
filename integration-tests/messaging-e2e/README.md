# Kernel-Isolated Messaging E10/E11 Fixture Preflight (Test-Only Candidate)

## Status: PREFLIGHT READY — EXISTING E10 WRITES REMAIN DISABLED/BLOCKED

This directory provides the reusable offline Firebase Auth + Firestore emulator image
build and kernel-isolated Compose preflight verifier for future Linux execution.
It does **not** modify production service code or weaken the existing fail-closed E10
guard committed at `dd668c974dd37fed608f8dee866e5bc0a2318457` under
`services/messaging-service/firebase/`.

## Source Pin & Isolation Invariants

- **Base commit**: `dd668c974dd37fed608f8dee866e5bc0a2318457`
- **Reused lockfile & rules**: `services/messaging-service/firebase/package-lock.json`
  (`firebase-tools@15.34.2`, `firebase@13.2.0`), `firestore.rules`, `firestore.indexes.json`
- **Network isolation**: Single Docker Compose network (`messaging_e2e_internal`) with
  `internal: true`, zero host-published ports (`ports:`), zero secondary/default network
  attachments, and `--pull never` at runtime.
- **No JVM proxy assumptions**: External Firestore/ADC/IMDS egress prevention is verified
  at the Linux kernel boundary (`docker network inspect Internal=true`, container
  `NetworkSettings.Networks` single-attachment check, `/proc/<messaging_pid>/net/route`
  zero default/gateway route, `ip -j route`, and in-network TCP probes to
  `169.254.169.254:80`, `1.1.1.1:443`, and `firestore.googleapis.com:443` returning
  `ENETUNREACH` / `EHOSTUNREACH` / `EAI_AGAIN`).
- **No ADC or production credentials**: Ambient cloud/ADC variables are rejected without
  echoing values; `messaging-service` uses a per-run ephemeral RSA-2048 `demo-tutornet`
  service-account JSON (`token_uri: http://127.0.0.1:1/forbidden`) with
  `FIREBASE_SERVICE_ACCOUNT_ID=""` for strictly offline custom-token signing and
  `SECURITY_MODE=JWT`.

## Gate Separation: Existing Guard vs E10 vs E11

| Gate | Scope | Current Status |
|---|---|---|
| `dd668c97` E10 guard (`services/messaging-service/firebase/`) | Fails closed before emulator start or first mutating HTTP write | **Preserved & unchanged** |
| **E10** (Emulator API + Auth/Firestore rules) | Real Identity JWTs, real Marketplace `/internal/v1/chat-eligibility`, Auth emulator `:9099` custom-token exchange, Firestore `:8085` + `firestore.rules` | **Blocked on real `TUTOR` eligibility fixture** |
| **E11** (Real PostgreSQL outbox + Kafka) | `POST /api/v1/conversations/{id}/messages` -> PG `conversations` + `platform_outbox_event` (`PUBLISHED`) + Kafka `messaging.events.v1` | **Blocked on real `TUTOR` eligibility fixture** |

## FB-10 `E2E-MSG-01`–`07` Acceptance Map

These are one shared acceptance matrix for the existing fixture and Web work. They are not a second fixture. The source and mocked checks below do not count as browser, emulator, staging, or live Firebase proof.

| ID | Scope and target | Required proof | Current state |
|---|---|---|---|
| `E2E-MSG-01` | Authorized conversation and own-user read marker; Auth/Firestore emulator plus Web browser | Sign in as A, open a server-listed room, verify `reads/{A Firebase UID}.lastReadAt` uses server time, listener/unread state remains correct after reload, repeated selection/effect writes once, and a failed write is visible and retryable. | Web source/mock tests `8/8` per worker 61; browser/emulator proof **NOT RUN**. |
| `E2E-MSG-02` | Third-user security denial; Auth/Firestore emulator plus Web/API | A non-member cannot read the room or write/read another user's marker; no forged UID or timestamp accepted. Rules owner 94 owns Rules abuse tests; backend owner 92 owns API authorization. | **NOT RUN**; requires reviewed emulator fixture and real eligibility identities. |
| `E2E-MSG-03` | Message replay/conflict; emulator + PostgreSQL/Kafka | Retry same idempotency key without duplicate message/event; conflict payload is rejected and state is unchanged. | **NOT RUN**; backend owner 92. |
| `E2E-MSG-04` | Dependency recovery; emulator + controlled service outage | Firestore-success/PG-or-Kafka failure and recovery/replay reconcile without duplicate dispatch; record outbox and broker evidence. | **NOT RUN**; needs isolated harness and backend evidence. |
| `E2E-MSG-05` | Foreground/background notification; deployed staging | Supported-browser FCM delivery and safe click/foreground behavior; no token or message content in logs. | **NOT RUN**; notification owner 93/85. No FCM call from this fixture. |
| `E2E-MSG-06` | Logout/account switch and pending epoch; Auth/Firestore emulator plus Web browser | Switch A → logout → B; A snapshots stop, later writes are not attributed to A, B writes only `reads/{B UID}`; an epoch change while a marker request is pending prevents subsequent stale writes. | Web source/mock tests `8/8` per worker 61; browser/emulator proof **NOT RUN**. |
| `E2E-MSG-07` | Deployed configuration readback; live staging, read-only | Verify approved Firebase project/database/location, deployed Rules/index versions, service image/config and egress posture; compare to the exact release SHA. Any later write test requires separate approval and cleanup evidence. | **BLOCKED / NOT RUN**; staging target and cloud access not verified. |

**Identity and cleanup boundary:** emulator rows use disposable Auth-emulator accounts and synthetic keys/tokens scoped to a unique run namespace. Never seed a Tutor role directly in PostgreSQL. Rows 01–04 remain blocked for positive chat writes until a real Identity-issued Tutor and Marketplace eligibility fixture is independently verified. Live staging uses only specifically approved synthetic accounts and run-scoped records; capture identifiers, delete only those records, then verify cleanup. Do not send FCM or make project writes from this source-only task. No credentials are printed or read by the preflight.

**Web coordination:** worker 61's required scenarios map to `E2E-MSG-01` (authorized room, server-time marker, reload, dedupe, visible error/retry), `E2E-MSG-02` (non-member/other-UID denial), and `E2E-MSG-06` (A→logout→B listener/write isolation and pending-epoch cancellation). Keep browser/emulator proof pending until the shared fixture is reviewed and an isolated execution slot is admitted.

## Deterministic Blocking Prerequisites

`preflight.py --mode preflight` deterministically exits with code `2` (`BLOCKED: ...`)
whenever any prerequisite is absent:

1. Non-Linux-x86_64 host or missing `/proc/self/stat`.
2. Any ambient cloud/ADC credential variable (`GOOGLE_APPLICATION_CREDENTIALS`, `AWS_*`,
   `AZURE_*`, `FIREBASE_TOKEN`, etc.).
3. Missing or ambiguous built fat JAR for `identity-service`, `marketplace-service`, or
   `messaging-service`, or a missing/mismatched reviewed SHA-256 for any of those JARs.
4. Missing local offline container image (`postgres:17-alpine`, `apache/kafka:4.1.0`,
   `axllent/mailpit:v1.27.0`, digest-pinned Temurin 21 JREs, or prebuilt
   `FIREBASE_EMULATORS_IMAGE` by local immutable image ID). External image references must
   be repository digests and match `docker image inspect`; tags and unknown digests block.
5. Missing/mismatched extracted Firestore emulator JAR cache receipt, source lockfile hash,
   or reviewed expected cache SHA-256.
6. Missing separately verified real `TUTOR` eligibility fixture (real live Marketplace
   offer or `LearningRelationship` without forbidden direct PostgreSQL role mutation).

## Offline Static Verification (Safe Anywhere)

```bash
python3 integration-tests/messaging-e2e/preflight.py --mode static-check
python3 -m unittest discover -s integration-tests/messaging-e2e -p "test_*.py" -v
```

## Eventual Leased Linux Commands (Do Not Execute Until Admitted)

### Stage 1 — Online Pre-Stage Build & Image Pull (Before Entering Isolated Run)

```bash
# Build the Auth+Firestore emulator image online during pre-stage from the repo root.
# The image build starts both emulators with the locked CLI; Auth is bundled in that
# package, while Firestore's downloaded JAR is cached and hashed separately.
docker build -f integration-tests/messaging-e2e/firebase-emulators.Dockerfile \
  -t tutornet/firebase-emulators:offline-dd668c97 .
# Pin the locally built emulator by immutable image ID, not by the build tag.
export FIREBASE_EMULATORS_IMAGE=$(docker image inspect --format '{{.Id}}' tutornet/firebase-emulators:offline-dd668c97)
# Extract provenance and the Firestore JAR as one fail-fast operation without starting
# the image. Provenance also records the Firebase CLI package integrity that supplies
# the Auth emulator; no separate Auth JAR is expected.
# Keep Stage 1 and Stage 2 in this shell: this fresh private directory is the sole output
# root for this attempt. mktemp creates it exclusively; errors/collisions abort, never reuse.
set -eu
secrets_parent=${RUN_SECRETS_DIR:?set RUN_SECRETS_DIR to a private parent directory}
mkdir -p "$secrets_parent"
test ! -L "$secrets_parent"
secrets_parent=$(realpath -e -- "$secrets_parent")
E2E_ATTEMPT_DIR=$(mktemp -d "$secrets_parent/messaging-e2e-attempt.XXXXXXXX")
RUN_SECRETS_DIR=$E2E_ATTEMPT_DIR
export E2E_ATTEMPT_DIR RUN_SECRETS_DIR
test "$(stat -c %a "$E2E_ATTEMPT_DIR")" = 700
test ! -e "$E2E_ATTEMPT_DIR/firebase-cache-provenance.json"
test ! -e "$E2E_ATTEMPT_DIR/firebase-cache-extraction.json"
test ! -e "$E2E_ATTEMPT_DIR/demo-firebase-sa.json"
mkdir "$E2E_ATTEMPT_DIR/firebase-emulators"
# The helper itself generates a disposable RSA key with OpenSSL, captures it in memory,
# and writes only the approved demo-tutornet JSON into this exact attempt directory. It
# rejects ambient cloud credentials, uses mode 0600 with exclusive creation, enforces the
# non-routable token URI, and never prints or persists a separate PEM file.
python3 integration-tests/messaging-e2e/preflight.py \
  --mode provision-demo-sa --secrets-dir "$RUN_SECRETS_DIR"
test -f "$RUN_SECRETS_DIR/demo-firebase-sa.json"
test "$(stat -c %a "$RUN_SECRETS_DIR/demo-firebase-sa.json")" = 600
cid=$(docker create "$FIREBASE_EMULATORS_IMAGE")
cleanup() { docker rm -f "$cid" >/dev/null 2>&1 || true; }
trap cleanup EXIT HUP INT TERM
container_image_id=$(docker inspect --format '{{.Image}}' "$cid")
test "$container_image_id" = "$FIREBASE_EMULATORS_IMAGE"
docker cp "$cid:/opt/firebase-cache/provenance.json" "$E2E_ATTEMPT_DIR/firebase-cache-provenance.json"
docker cp "$cid:/opt/firebase-cache/firebase/emulators/." \
  "$E2E_ATTEMPT_DIR/firebase-emulators/"
set -- "$E2E_ATTEMPT_DIR"/firebase-emulators/cloud-firestore-emulator-*.jar
test "$#" -eq 1
test -f "$1"
E2E_FIREBASE_EMULATOR_JAR=$1
export E2E_FIREBASE_EMULATOR_JAR
python3 - "$E2E_ATTEMPT_DIR" "$container_image_id" <<'PY'
import hashlib, json, os, pathlib, sys, tempfile
root = pathlib.Path(sys.argv[1])
files = {
    "provenanceSha256": root / "firebase-cache-provenance.json",
    "emulatorJarSha256": pathlib.Path(os.environ["E2E_FIREBASE_EMULATOR_JAR"]),
}
manifest = {
    "sourceImageId": sys.argv[2],
    "files": {name: hashlib.sha256(path.read_bytes()).hexdigest() for name, path in files.items()},
}
fd, temporary = tempfile.mkstemp(prefix="firebase-cache-extraction.", dir=root)
try:
    with os.fdopen(fd, "w", encoding="utf-8") as stream:
        json.dump(manifest, stream, sort_keys=True)
        stream.write("\n")
        stream.flush()
        os.fsync(stream.fileno())
    os.replace(temporary, root / "firebase-cache-extraction.json")
finally:
    if os.path.exists(temporary):
        os.unlink(temporary)
PY
cleanup
trap - EXIT HUP INT TERM

# Build service JARs sequentially
(cd services/identity-service && ./mvnw -B -ntp -DskipTests package)
(cd services/marketplace-service && ./mvnw -B -ntp -DskipTests package)
(cd services/messaging-service && ./mvnw -B -ntp -DskipTests package)

# Resolve each external image to a reviewed immutable repository digest and pre-pull that exact reference.
# Unknown or mutable refs must block; do not substitute invented digest values.
docker pull "$E2E_POSTGRES_IMAGE"   # must be repo@sha256:<64 lowercase hex>
docker pull "$E2E_KAFKA_IMAGE"     # must be repo@sha256:<64 lowercase hex>
docker pull "$E2E_MAILPIT_IMAGE"   # must be repo@sha256:<64 lowercase hex>
docker pull eclipse-temurin:21-jre-noble@sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f
docker pull eclipse-temurin:21-jre-alpine@sha256:51ab5e3302e7141ce665ca3ea85e8b5cd648eafbc3c0c90dd79d6537684e4555

# Record SHA-256 values from the exact pre-staged identity/marketplace/messaging JARs and
# extracted emulator JAR in the private run environment; empty/unknown values block.
# E2E_IDENTITY_SERVICE_JAR_SHA256=<reviewed 64-hex digest>
# E2E_MARKETPLACE_SERVICE_JAR_SHA256=<reviewed 64-hex digest>
# E2E_MESSAGING_SERVICE_JAR_SHA256=<reviewed 64-hex digest>
```

### Stage 2 — Isolated Preflight & Kernel-Isolation Verification (No Mutating Writes)

```bash
: "${E2E_ATTEMPT_DIR:?run Stage 1 in this shell to establish a fresh attempt directory}"
test "${RUN_SECRETS_DIR:?}" = "$E2E_ATTEMPT_DIR"
test -d "$E2E_ATTEMPT_DIR"
test -f "$E2E_ATTEMPT_DIR/firebase-cache-provenance.json"
test -f "$E2E_ATTEMPT_DIR/firebase-cache-extraction.json"
test -f "$E2E_ATTEMPT_DIR/demo-firebase-sa.json"
export FIREBASE_EMULATORS_IMAGE=sha256:<reviewed-local-image-id>
export E2E_FIREBASE_CACHE_PROVENANCE_FILE="$E2E_ATTEMPT_DIR/firebase-cache-provenance.json"
export E2E_FIREBASE_CACHE_EXTRACTION_RECEIPT_FILE="$E2E_ATTEMPT_DIR/firebase-cache-extraction.json"
test -f "${E2E_FIREBASE_EMULATOR_JAR:?resolve the Firestore JAR during Stage 1}"
# Set the following only to the reviewed SHA-256 of the single extracted cache JAR.
export E2E_FIREBASE_EMULATOR_JAR_SHA256=<reviewed-64-hex-sha256>
# Deterministic preflight gate (will remain BLOCKED until real TUTOR eligibility fixture is admitted)
python3 integration-tests/messaging-e2e/preflight.py --mode preflight

# Future isolated startup (only after complete fixture admission; always --pull never):
# docker compose --project-name "tn-msg-e2e-<run-id>" \
#   --file integration-tests/messaging-e2e/compose.internal.yaml \
#   up -d --pull never --wait
#
# Verify kernel isolation inside the isolated network before any write:
# docker network inspect "tn-msg-e2e-<run-id>_messaging_e2e_internal" --format '{{.Internal}}'
# docker compose --project-name "tn-msg-e2e-<run-id>" \
#   --file integration-tests/messaging-e2e/compose.internal.yaml \
#   run --rm --no-deps preflight-probe "ip -j route"
# Collect the actual Compose project/service labels, IDs, PIDs/start ticks, process command/JAR
# SHA, container env/mounts/routes, and DNS/routing failures. Supply the exact launch receipt,
# process proof, and resolved bind sources to verify_running_isolation_and_ownership(); do not
# issue any POST until it passes. Metadata (169.254.169.254) and public-IP probes must fail with
# route errors; Firestore may fail with a route or DNS error. ECONNREFUSED is never proof.
# This repository tranche has no runtime evidence collector yet, so all E2E writes remain blocked.
```

### Owned Attempt Cleanup

After an admitted run is stopped, preserve its nonsecret receipts in an existing protected
directory outside the attempt. The cleanup below is not part of preflight and must only be
run after evidence retention is confirmed. It deletes the synthetic signing key with the
owned attempt directory.

```bash
test "$RUN_SECRETS_DIR" = "$E2E_ATTEMPT_DIR"
: "${E2E_RECEIPTS_DIR:?set E2E_RECEIPTS_DIR to an existing protected directory}"
test -d "$E2E_RECEIPTS_DIR"
test ! -L "$E2E_RECEIPTS_DIR"
receipts_dir=$(realpath -e -- "$E2E_RECEIPTS_DIR")
test "$receipts_dir" = "$E2E_RECEIPTS_DIR"
canonical_parent=$(realpath -e -- "$secrets_parent")
canonical_attempt=$(realpath -e -- "$E2E_ATTEMPT_DIR")
test "$canonical_parent" = "$secrets_parent"
test "$canonical_attempt" = "$E2E_ATTEMPT_DIR"
test ! -L "$secrets_parent"
test ! -L "$E2E_ATTEMPT_DIR"
test "$(dirname -- "$canonical_attempt")" = "$canonical_parent"
attempt_basename=$(basename -- "$canonical_attempt")
[[ "$attempt_basename" =~ ^messaging-e2e-attempt\.[A-Za-z0-9]{8}$ ]]
if [[ "$receipts_dir" == "$canonical_attempt" ||
      "$receipts_dir" == "${canonical_attempt%/}/"* ||
      "$canonical_attempt" == "${receipts_dir%/}/"* ]]; then
  echo "receipt and attempt directories overlap" >&2
  exit 1
fi
for receipt in firebase-cache-provenance.json firebase-cache-extraction.json \
               preflight-receipt.json launch-receipt.json runtime-evidence.json; do
  source="$canonical_attempt/$receipt"
  if [[ -e "$source" || -L "$source" ]]; then
    test -f "$source" && test ! -L "$source"
  fi
done
# The helper requires both directories to be canonical and owned by the current user. It
# copies only the allowlist with O_EXCL|O_NOFOLLOW, mode 0600, and verifies each SHA-256;
# existing files and dangling symlinks are hard failures with no overwrite.
python3 integration-tests/messaging-e2e/preflight.py \
  --mode preserve-receipts --attempt-dir "$canonical_attempt" --receipts-dir "$receipts_dir"
# Do not continue unless at least the two image-cache receipts were retained.
test -s "$receipts_dir/firebase-cache-provenance.json"
test -s "$receipts_dir/firebase-cache-extraction.json"
test "$(realpath -e -- "$E2E_ATTEMPT_DIR")" = "$canonical_parent/$(basename -- "$canonical_attempt")"
rm -rf -- "$canonical_attempt"
```
