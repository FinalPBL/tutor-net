# Local upstream E2E case

W132 runs `AiUpstreamE2ETest` with `TUTORNET_LOCAL_E2E=true`, real local AI,
Marketplace, and Search endpoints, and protected inputs
`AI_BASE_URL`, `LOCAL_E2E_AI_OPPORTUNITY_ID`, `LOCAL_E2E_AI_LEARNER_JWT`,
`LOCAL_E2E_AI_NON_LEARNER_JWT`, and `LOCAL_E2E_AI_EXPECTED_TUTOR_ID`. The
expected tutor ID must come from the supplied real Search fixture; the driver
rejects a non-empty response that cannot be attributed to it. The exact Maven/Surefire summary is required;
missing inputs mean `NOT_RUN`.

Invocation from `services/ai-matching-service`:
`.\mvnw.cmd -Dtest=AiUpstreamE2ETest test`

W132 runs this flow with real local Marketplace and Search endpoints and a valid learner JWT:

1. POST an eligible Marketplace opportunity and retain only its opaque UUID.
2. POST `/api/v1/ai/matching/recommendations` with the learner bearer token.
3. Verify Marketplace and Search receive the forwarded bearer context, eligibility is sourced from their responses, and deterministic ranking is preserved.
4. Stop either upstream or remove a required dependency field and verify the service returns its honest dependency/unavailable result; never substitute fixtures.

When `LOCAL_E2E_AI_CLOSED_OPPORTUNITY_ID` is supplied, the driver also asserts
that a real closed/empty opportunity returns an empty `items` array with the
normal contract, rather than a fixed recommendation fixture.

Evidence must contain only HTTP statuses, contract fields, opaque IDs, and unavailable-reason codes; never JWTs, passwords, or cloud credentials.
