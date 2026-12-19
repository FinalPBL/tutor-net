# TutorNET Marketplace Service

Marketplace owns learner tutoring opportunities, tutor offers, and the accepted-offer learning
relationship. It is a deployable Spring Boot 4.1 / Java 21 service built from the golden platform.

## FR-06 API

All endpoints require a signed Identity JWT. The actor id comes from `sub`; role claims are mapped
to `ROLE_LEARNER` and `ROLE_TUTOR` after RS256, issuer, audience, expiry, and JWKS validation.

| Method | Endpoint | Authorized actor | Purpose |
|---|---|---|---|
| POST | `/api/v1/opportunities` | LEARNER | Create an opportunity |
| GET | `/api/v1/opportunities` | authenticated | List open opportunities |
| GET | `/api/v1/opportunities/mine` | LEARNER | List the learner's own opportunities |
| GET | `/api/v1/opportunities/{id}` | authenticated | View an opportunity |
| PUT | `/api/v1/opportunities/{id}` | owning LEARNER | Replace details while `OPEN` |
| POST | `/api/v1/opportunities/{id}/cancel` | owning LEARNER | Cancel while `OPEN` |
| POST | `/api/v1/opportunities/{id}/offers` | TUTOR | Submit one offer |
| GET | `/api/v1/opportunities/{id}/offers` | owning LEARNER | List offers with per-row `savedByLearner` state |
| GET | `/api/v1/opportunities/{id}/saved-offers` | owning LEARNER | List saved tutor applicants for that request |
| PUT | `/api/v1/opportunities/{id}/offers/{offerId}/save` | owning LEARNER | Save an applicant without changing offer state |
| DELETE | `/api/v1/opportunities/{id}/offers/{offerId}/save` | owning LEARNER | Unsave an applicant without changing offer state |
| POST | `/api/v1/offers/{id}/accept` | owning LEARNER | Accept one offer and create a relationship |
| POST | `/api/v1/offers/{id}/reject` | owning LEARNER | Reject a pending offer |

Opportunity details include `subjectId`, `gradeId`, title, learning requirements, teaching mode,
location/platform, sessions per week, fee, expected start date, and preferred time windows.

## Workflow and consistency

The opportunity row is pessimistically locked before offer submission, cancellation, or acceptance.
The database also enforces one accepted offer per opportunity and one offer per tutor/request.
Acceptance saves the accepted offer, rejects other pending offers, closes the opportunity, creates
the learning relationship, and appends outbox events in one transaction. A rollback publishes none
of those events.

Learners save applicants against their own request using the stable offer/application ID. A unique
`(learner_user_id, offer_id)` key makes save and unsave retries safe; the request owner and request-to-offer
relationship are checked on every operation. Saved applicants are listed by `savedAt DESC, offerId DESC`
with the standard bounded page parameters. Saving an applicant does not accept, reject, or otherwise mutate
the offer lifecycle. The owner-only applicant list includes each row's persisted `savedByLearner` flag so the
client can render stars for the current page without fetching unrelated saved pages.

## Controlled contract gap

`subjectId` and `gradeId` are stored as logical references only. Skill Service is pending and no live
Skill endpoint or production dependency is invented here. Until the approved Skill contract exists,
Marketplace validates that both identifiers are present and well-formed; reference existence and
authorization remain a follow-up integration task.

## Verification

```cmd
.\mvnw.cmd -U -B -ntp clean verify
```

The full gate includes unit tests, ArchUnit, Spotless, JaCoCo, CycloneDX SBOM, and Testcontainers
PostgreSQL/Kafka integration tests. If Docker is unavailable, those integration tests are `NOT_RUN`.
