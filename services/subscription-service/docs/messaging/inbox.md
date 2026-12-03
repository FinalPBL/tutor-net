# Inbox / Idempotent Consumer

`InboxService` is an optional platform capability, disabled by default and enabled only when
`platform.messaging.inbox.enabled=true`. It records consumer/event pairs in
`platform_inbox_event` so services can deduplicate redelivered Kafka events.

```java
inboxService.executeOnce(consumer, eventId, action);
```

The first successful claim runs the action. Duplicate or concurrent uniqueness conflicts return
`false` and skip the action. This is logical deduplication, not exactly-once Kafka delivery. If the
action throws, the surrounding transaction can roll back the claim.

The optional schema is provided by
`db/migration/optional/inbox/V300__create_inbox_table.sql`, loaded only when the capability is
enabled. See `InboxServiceTest` for claim, duplicate, failure, and purge behavior.
