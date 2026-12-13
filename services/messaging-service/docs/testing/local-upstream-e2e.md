# Guarded local Messaging upstream flow

This opt-in driver exercises the local Identity/Marketplace/Messaging path and Firebase Auth and
Firestore emulators. It sends a matched conversation request and signs the JWT actor into Auth using
Messaging's custom token. Its REST message send/retry is compatibility coverage for the retained
server-authoritative `POST /api/v1/conversations/{id}/messages` client; it is not browser direct-send
acceptance. Browser acceptance must instead sign in with the custom token, create an authenticated
member message with the Firebase SDK transaction (including the room sequence), observe it with
`onSnapshot`, and verify server reconciliation of any missing dispatch into the outbox. The driver also
checks member read-marker rules and stranger room/read denial.

## Prerequisites

- Java 21 and Node.js with the dependencies in `firebase/package-lock.json` already installed.
- A disposable local Identity, Marketplace, and Messaging runtime. Marketplace must authorize the
  supplied learner/tutor pair. Messaging must use the local Firebase project `demo-tutornet`, with
  Auth at `127.0.0.1:9099` and Firestore at `127.0.0.1:8085`.
- A Messaging base URL on loopback and protected JWTs from the local Identity runtime for the
  learner and stranger, plus their opaque user IDs and the tutor's opaque user ID. Do not put JWTs
  or tokens in logs, command history, reports, or source files.
- Required inputs are `MESSAGING_BASE_URL`, `LOCAL_E2E_LEARNER_JWT`,
  `LOCAL_E2E_LEARNER_USER_ID`, `LOCAL_E2E_TUTOR_USER_ID`, and
  `LOCAL_E2E_STRANGER_JWT`. `FIREBASE_AUTH_EMULATOR_HOST` and
  `FIRESTORE_EMULATOR_HOST` must be loopback `host:port` values. The project ID is fixed to
  `demo-tutornet`.
- Firebase Admin configured only for the local emulator and a test-only signing key. Do not use
  Application Default Credentials, service-account credentials for a real project, or any cloud
  Firebase project.

The driver rejects a non-loopback Messaging origin and non-loopback emulator hosts. It is disabled
unless `TUTORNET_LOCAL_E2E=true`; with the variable unset, the upstream flow is skipped.

## Exact invocation

From `services/messaging-service/firebase` in PowerShell, after the prerequisites are verified:

```powershell
$env:TUTORNET_LOCAL_E2E = 'true'
$env:MESSAGING_BASE_URL = 'http://127.0.0.1:<messaging-port>'
$env:FIREBASE_AUTH_EMULATOR_HOST = '127.0.0.1:9099'
$env:FIRESTORE_EMULATOR_HOST = '127.0.0.1:8085'
$env:FIREBASE_PROJECT_ID = 'demo-tutornet'
# Set the four LOCAL_E2E_* values above from protected local test inputs; never print them.
npm run test:local-upstream
```

The runtime command is exactly `node --test local-upstream.e2e.test.js`. A skipped test or an exit
code without a retained test summary is `NOT_RUN`, not upstream evidence. The driver creates one
conversation and message in the disposable local systems; use a fresh isolated fixture, and do not
point it at shared or production data.
