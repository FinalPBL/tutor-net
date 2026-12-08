# Local upstream E10 harness

## Status: BLOCKED

The `test:local-upstream` entrypoint and the opted-in E10 test fail closed before Firebase
startup or the first mutating Messaging request. Environment variables, a loopback health
URL, and a controller lease do not prove which process owns the API or where its Firestore
client sends writes.

The existing `MessagingFlowIT` is an isolated in-process MockMvc test with a Firestore
emulator container and a generated throwaway service account. It is not an externally
reachable Messaging process, does not include the Auth emulator required by the E10 client
flow, and does not enforce an outbound network boundary.

The missing fixture must be owned and started by the harness and verify the actual Messaging
process uses `demo-tutornet` and loopback Firestore, uses only non-live test credentials, and
cannot make external Firestore egress. This is especially important because
`FirebaseConfiguration` loads the configured service-account file or Application Default
Credentials before applying the Firestore emulator host. A Firestore emulator host setting
alone is insufficient. Do not remove the block based only on environment declarations or
health responses.

The existing `test` script and production configuration are unchanged. This blocked harness
does not start services or emulators, access credentials, or exercise live FCM.

## Runtime evidence collector status

`scripts/collect_e10_e11_runtime_evidence.py` collects evidence from an already-running,
admitted Linux fixture. It does not run Compose, create or start a container, pull an image,
or issue a mutating HTTP request. It requires the exact `tn-msg-e2e-<run-id>` project, an
existing private attempt directory named `messaging-e2e-attempt.<8-character-run-id>`, a
successful `preflight-receipt.json` with image and JAR admissions, and the same exported
read-only fixture paths used by Compose (`IDENTITY_JAR_PATH`, `MARKETPLACE_JAR_PATH`,
`MESSAGING_JAR_PATH`, and `RUN_SECRETS_DIR`).

Run it only after a fixture has been admitted and started by its authorized owner:

```bash
python3 services/messaging-service/scripts/collect_e10_e11_runtime_evidence.py \
  --project "$COMPOSE_PROJECT_NAME" --attempt-dir "$E2E_ATTEMPT_DIR"
```

The collector reads Docker Compose service IDs, container/network/volume inspection data,
the Messaging PID, `/proc` environment and routes, the mounted Messaging JAR digest, the
three required network-egress failures, seven direct read-only endpoint statuses, and a
bounded Messaging log hash/count summary. Raw logs are not stored. It re-inspects every
container after collection and blocks if its identity, configuration, state, PID, or process
start ticks changed. It passes observations to the existing
`verify_running_isolation_and_ownership` verifier. Only after that verifier succeeds does it
write `launch-receipt.json` and `runtime-evidence.json` using the verifier's exclusive
receipt writer. The runtime receipt is published before the launch receipt, which is the
success marker; publication failure rolls back the first file. Missing, malformed,
mismatched, redirected, reachable, or unsafe evidence returns `NOT_COLLECTED` and publishes
neither receipt. The collector never enables E10 writes.

**Current admission blocker:** the root preflight cannot currently return a successful
receipt. `run_preflight()` calls `assert_identity_key_provenance_available()`, and that helper
unconditionally raises because synthetic Identity signing/mail key provenance is unavailable.
Therefore this collector cannot reach live collection until that separate admission contract
is resolved. This service-owned change does not alter the root preflight or claim a runtime
pass.

Optional preservation is a separate explicit post-collection action. Pass
`--preserve-receipts-dir` only for an existing, canonical, private directory outside the
attempt and only when the required Firebase cache provenance and extraction receipts are
already present; the existing verifier enforces those ownership and no-overwrite checks.
The collector's unit tests use mocks/offline data only. This implementation task did not
start Compose or collect runtime evidence, so E10/E11 remain blocked and no runtime pass is
claimed.

## Separate PostgreSQL and Kafka evidence

E10 covers the Firebase/client and Messaging API path; it does not prove PostgreSQL or Kafka
behavior. Record those receipts independently:

- `NotificationUpstreamE2ETest.directKafkaEventCreatesOneInboxRowAndReadStatePersists`
  verifies duplicate direct Kafka delivery, a single Notification inbox item, consumer
  progress past the replay offset, and persisted read state. Direct injection does not prove
  Messaging's PostgreSQL outbox.
- `NotificationUpstreamE2ETest.messagingRestSendProducesNotificationThroughTheRealChain`
  verifies a real Messaging REST send is observed by Notification. Capture the matching
  Messaging PostgreSQL outbox state and Kafka topic/partition/offset and consumer receipt
  separately; do not infer them from E10 or from the Notification assertion alone.
