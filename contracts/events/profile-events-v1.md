# Profile Events v1

Profile publishes to `profile.events.v1`, keyed by `userId`. `profile.changed` may include the
additive card fields `displayName`, `avatarUrl`, and `updatedAt`; `avatarUrl` is the Profile API
route, never a storage object key or presigned URL. Feed copies these fields into existing card
payloads asynchronously and does not call Profile while serving a read.

`profile.rate.changed` remains a profile/rate notification and is not used to render Feed cards.
Consumers must tolerate legacy `profile.changed` payloads containing only `userId`.
