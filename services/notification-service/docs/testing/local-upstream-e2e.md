# Guarded local Notification upstream driver

`NotificationUpstreamE2ETest` is an opt-in driver for already-running local services. Its direct
Kafka case publishes the same `messaging.message.sent` event twice, waits for the Notification
consumer group to commit the exact replay offset, verifies one matching inbox row, and marks it
read. Its relay case sends through Messaging REST and checks the resulting `NEW_MESSAGE` inbox item.
Pure tests also verify that remote runtime addresses are rejected and that matching selects the
expected message.

## Prerequisites

- Java 21 and the Notification Maven Wrapper.
- A disposable local Kafka, PostgreSQL, and Notification runtime; for the full relay case, an
  already-running local Messaging service and an eligible conversation are also required.
- Kafka and both HTTP service URLs must be loopback addresses. The test rejects non-loopback HTTP
  origins and Kafka bootstrap addresses. Do not use a gateway or remote broker.
- Protected local Identity JWTs and opaque fixture IDs named by the test. Never record tokens,
  credentials, or private data in the test output or reports.
- Both cases require `NOTIFICATION_BASE_URL` and `LOCAL_E2E_NOTIFICATION_JWT`. The direct Kafka
  replay case also requires `LOCAL_KAFKA_BOOTSTRAP_SERVERS`,
  `LOCAL_E2E_NOTIFICATION_RECIPIENT_ID`, `LOCAL_E2E_NOTIFICATION_SENDER_ID`, and
  `LOCAL_E2E_NOTIFICATION_CONVERSATION_ID`. The Messaging relay case additionally requires
  `MESSAGING_BASE_URL`, `LOCAL_E2E_MESSAGING_JWT`,
  `LOCAL_E2E_MESSAGING_CONVERSATION_ID`, and `LOCAL_E2E_MESSAGING_MESSAGE_ID`.
- Enable only the already-approved local Kafka/Inbox runtime outside this test process. Keep
  `FIREBASE_ENABLED=false`; this flow exercises inbox persistence and makes no FCM delivery.
- The Kafka topic and database used by the run must be disposable and isolated. The direct Kafka
  case writes duplicate event records and the relay case writes a message through Messaging REST.

The class is tagged `local-e2e` and the service calls are skipped unless
`TUTORNET_LOCAL_E2E=true`. With that variable unset, only the side-effect-free address and matching
guard tests run.

## Exact invocation

From `services/notification-service` in PowerShell, after verifying the prerequisites and loading
protected local values into the process environment:

```powershell
$env:TUTORNET_LOCAL_E2E = 'true'
.\mvnw.cmd -B -ntp '-Dtest=NotificationUpstreamE2ETest' test
```

Run only when the disposable local services and fixtures are ready. A skipped case or missing
Surefire summary is `NOT_RUN`; this selector is not a substitute for the heavyweight service gate
or an end-to-end result from services that were not running.
