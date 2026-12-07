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
