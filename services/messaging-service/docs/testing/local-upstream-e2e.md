# Local upstream E10 E2E case

This is an execution handoff for W132. It is not a unit-test pass and it must
not use the component stub, fake HTTP servers, automatic containers, a cloud
Firebase project, a service account, or Google credentials.

The opt-in entrypoint is `firebase/local-upstream.e2e.test.js`. Run it only
with verified loopback endpoints and protected local fixture inputs:

```text
TUTORNET_LOCAL_E2E=true
MESSAGING_BASE_URL=<verified local Messaging HTTP endpoint>
FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
FIRESTORE_EMULATOR_HOST=127.0.0.1:8085
FIREBASE_PROJECT_ID=demo-tutornet
LOCAL_E2E_LEARNER_JWT=<protected runtime input; never record>
LOCAL_E2E_LEARNER_USER_ID=<opaque local user id>
LOCAL_E2E_TUTOR_USER_ID=<opaque local user id>
LOCAL_E2E_STRANGER_JWT=<protected local authenticated user input; never record>
```

W132 must first create or select the learner/tutor through the real local
Identity and Marketplace services and retain only opaque IDs. The conversation
POST is accepted only when the real Marketplace eligibility path authorizes the
matched pair. The entrypoint then POSTs `/api/v1/chat-token`, signs in with the
Firebase client SDK against Auth emulator `9099`, sends through the protected
Messaging REST endpoint, retries the same `messageId`, and checks the 201/200
idempotency contract. It listens to the message through Firestore `8085`,
proves direct client message writes are denied by rules, and writes the member's
server-timestamp read marker. It reads that marker back, rejects learner writes
under the tutor UID, then signs a real stranger into Auth emulator via that
user's Messaging chat-token and proves stranger message reads/read-marker writes
are denied. The test never uses the Admin SDK or a synthetic auth context.

After the flow, W132 performs the owner-only read-only proofs: the Firestore
message and dispatch documents are visible under the authorized member, and
the owned PostgreSQL outbox contains one matching row in
`platform_outbox_event` (`message_key`, `event_type`, `payload`, `status`, and
`attempts` only). To prove recovery, allow the service recovery job to process
the same dispatch and verify no duplicate outbox row; do not mutate the DB from
the evidence query. Record only status/counts and opaque message/event IDs.

The test is skipped unless `TUTORNET_LOCAL_E2E=true`; a skipped or exit-0 run
without a retained test summary is `NOT_RUN`, never functional E2E evidence.
Never persist or report JWTs, passwords, custom tokens, service-account JSON,
or cloud credential material.
