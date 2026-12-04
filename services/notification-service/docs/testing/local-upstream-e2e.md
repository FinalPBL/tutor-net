# Local upstream E2E case

W132 runs `NotificationUpstreamE2ETest` only after Kafka, PostgreSQL, Notification,
and Messaging are already running. `NotificationFlowIT` is component/infrastructure
evidence only: it uses Testcontainers, MockMvc, and a mock JWT decoder.

Required protected local inputs are `NOTIFICATION_BASE_URL`,
`LOCAL_KAFKA_BOOTSTRAP_SERVERS`, `LOCAL_E2E_NOTIFICATION_JWT`,
`LOCAL_E2E_NOTIFICATION_RECIPIENT_ID`, `LOCAL_E2E_NOTIFICATION_SENDER_ID`, and
`LOCAL_E2E_NOTIFICATION_CONVERSATION_ID`. Run the exact test selector with
`TUTORNET_LOCAL_E2E=true` and retain the Maven/Surefire summary. The test sends
the same opaque event twice to `messaging.events.v1`, verifies one Inbox row,
then marks it read through REST and verifies `readAt` persists.

Invocation from `services/notification-service`:
`.\mvnw.cmd -Dtest=NotificationUpstreamE2ETest test`

The direct-Kafka case proves Notification consumer/Inbox behavior only; it does
not prove that Messaging produced the event. The same class also has the full
chain case, requiring `MESSAGING_BASE_URL`, `LOCAL_E2E_MESSAGING_JWT`,
`LOCAL_E2E_MESSAGING_CONVERSATION_ID`, and `LOCAL_E2E_MESSAGING_MESSAGE_ID`.
It POSTs the message to Messaging REST and waits for the corresponding real
`NEW_MESSAGE` Inbox item. W132 must run it with the eligible conversation
fixture and record Messaging response, outbox/Kafka delivery, and Notification
evidence separately.

W132 runs this flow only after Kafka, PostgreSQL, and the Messaging upstream are already running:

1. Publish a real `messaging.message.sent` envelope from Messaging through local Kafka.
2. Verify Notification consumes it with `platform.messaging.inbox.enabled=true`.
3. Replay the same event ID and verify no second notification row is created.
4. Query the authenticated recipient's list and unread count, mark the notification read, then verify the count reaches zero.
5. Keep `FIREBASE_ENABLED=false` for this campaign path unless an approved local FCM endpoint is explicitly provided; never send to cloud FCM.

Evidence must contain only endpoint/status/count results and opaque IDs; never tokens, passwords, service-account material, or JWTs.
