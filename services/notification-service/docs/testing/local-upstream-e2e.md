# Local upstream E2E case

W132 runs this flow only after Kafka, PostgreSQL, and the Messaging upstream are already running:

1. Publish a real `messaging.message.sent` envelope from Messaging through local Kafka.
2. Verify Notification consumes it with `platform.messaging.inbox.enabled=true`.
3. Replay the same event ID and verify no second notification row is created.
4. Query the authenticated recipient's list and unread count, mark the notification read, then verify the count reaches zero.
5. Keep `FIREBASE_ENABLED=false` for this campaign path unless an approved local FCM endpoint is explicitly provided; never send to cloud FCM.

Evidence must contain only endpoint/status/count results and opaque IDs; never tokens, passwords, service-account material, or JWTs.
