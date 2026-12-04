# Local upstream E2E case

W132 runs this flow with real local Marketplace and Search endpoints and a valid learner JWT:

1. POST an eligible Marketplace opportunity and retain only its opaque UUID.
2. POST `/api/v1/ai/matching/recommendations` with the learner bearer token.
3. Verify Marketplace and Search receive the forwarded bearer context, eligibility is sourced from their responses, and deterministic ranking is preserved.
4. Stop either upstream or remove a required dependency field and verify the service returns its honest dependency/unavailable result; never substitute fixtures.

Evidence must contain only HTTP statuses, contract fields, opaque IDs, and unavailable-reason codes; never JWTs, passwords, or cloud credentials.
