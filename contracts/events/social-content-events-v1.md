# Social Content Events v1

Feed consumes Post lifecycle events from the `social-content.events` Kafka topic. Kafka keys are
`postId`, which keeps a Post's events ordered within a partition. The envelope uses the shared
platform `EventEnvelope` format and the outbox guarantees at-least-once delivery; consumers must
deduplicate using `eventId` and tolerate redelivery.

Supported `eventType` values:

- `social-content.post.created.v1`
- `social-content.post.updated.v1`
- `social-content.post.moderated.v1`
- `social-content.post.deleted.v1`

All event payloads use this schema:

```json
{
  "postId": "UUID",
  "authorUserId": "UUID",
  "content": "string",
  "imageObjectKey": "string or null",
  "status": "ACTIVE | HIDDEN | DELETED",
  "createdAt": "ISO-8601 instant",
  "updatedAt": "ISO-8601 instant"
}
```

Create/update/moderation events carry the current Post status. Delete emits a tombstone-shaped
payload with `status=DELETED`, allowing Feed to remove the Post without querying this service.
Comment and Like mutations do not emit events in v1. No User profile data or presigned image URL is
published; `imageObjectKey` is the service-owned MinIO key.
