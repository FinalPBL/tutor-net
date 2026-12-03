# Marketplace Reference Contract

Marketplace owns opportunity records. Skill Service owns the `subjects` and
`grades` catalogs and their lifecycle. Marketplace must not read Skill Service's
database or import its persistence classes.

## References

Marketplace stores `subjectId` and `gradeId` as logical references. A reference
is valid only when the corresponding Skill Service catalog row exists and has
`status = ACTIVE` at the time the opportunity is created or updated.

Skill Service exposes read-only catalog queries for this purpose:

- `GET /api/v1/subjects/{id}`
- `GET /api/v1/grades/{id}`
- `GET /api/v1/subjects?activeOnly=true`
- `GET /api/v1/grades?activeOnly=true`

The item endpoints return the catalog representation, including `id`, `code`,
`name`, and `status`. Marketplace should treat a missing item as invalid and an
`INACTIVE` item as unavailable for new or changed opportunities. Existing
opportunities retain their stored IDs; deactivation does not rewrite Marketplace
data.

## Failure behavior

Marketplace owns the user-facing validation response. It should reject an
invalid or inactive reference with its normal validation/problem-details
contract (normally HTTP 422 for a semantically invalid catalog reference, or
409 when the Marketplace state transition is otherwise conflicting). It must
not translate a Skill Service outage into a successful write.

If Skill Service is unavailable or times out, Marketplace fails closed and
returns its dependency-unavailable problem. No retry is assumed by this
document; timeout, retry, circuit-breaker, and cache policy require a separate
Marketplace operations decision.

## Ownership and authorization

Skill Service authorizes catalog writes to `ADMIN` and authorizes tutor
capability writes only for a `TUTOR` whose JWT subject matches the path user ID.
Catalog reads are authenticated read-only operations. Marketplace uses its
approved service-to-service identity when deployed; it must not use an end-user
ID or request-body role as service authorization.

This is a contract only. It does not add a live Marketplace dependency or
modify Marketplace source, migrations, worktrees, or PR #37.
