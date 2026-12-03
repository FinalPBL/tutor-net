# Engineering Recipes

- [`add-idempotent-operation.md`](add-idempotent-operation.md) — explicit keyed-replay operations
- [`add-versioned-resource-update.md`](add-versioned-resource-update.md) — service-owned ETag/If-Match updates

Use these together with the capability map and anti-duplication index; they do not replace the
architecture boundary rules in [`AGENTS.md`](../../AGENTS.md). For a future service's command/query
use cases, follow [`../architecture/cqrs.md`](../architecture/cqrs.md); this template has no
CQRS-specific recipe or runtime infrastructure.
