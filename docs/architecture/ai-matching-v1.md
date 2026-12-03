# AI matching v1 architecture gate

Status: `IMPLEMENTED BASELINE — deterministic owner-data retrieval is available;
availability/timezone remains explicitly unavailable.`

This implementation covers the TutorNET matching/recommendation boundary described by
[`contracts/openapi/ai-matching/v1.yaml`](../../contracts/openapi/ai-matching/v1.yaml).
The runtime service is `services/ai-matching-service/`. It adds no model dependency,
private messaging flow, or paid provider requirement.

## Contract and ownership

- Identity remains authoritative for the authenticated session and account state.
- Profile remains authoritative for visibility, subjects, grades, delivery mode,
  location, availability, and tutor rate data.
- Opportunity/Marketplace remains authoritative for the open opportunity and its
  requirements.
- Matching consumes Marketplace and Search REST contracts only; it does not import
  another service's entities or persistence internals.
- The response exposes source revisions and human-readable evidence so a client can
  explain every returned match.

## Decision pipeline

1. Validate the caller's JWT/session and authorization for the opportunity.
2. Read a consistent snapshot or reject with `409` when required source revisions
   cannot be aligned.
3. Apply hard eligibility first. Reject a candidate if any required condition fails:
   active account, public/eligible profile, opportunity status `OPEN`, subject and
   grade compatibility, delivery-mode compatibility, availability overlap, and
   rate/location constraints when present in the opportunity.
4. Produce one or more reason codes from the passed predicates. An ineligible
   candidate is never ranked or returned.
5. Sort eligible candidates by a documented lexicographic `rankKey`, not invented
   numeric weights. The first baseline key is complete hard-constraint coverage;
   remaining keys are only explicitly approved, observable tie-breaks. Tutor UUID is
   the final stable tie-breaker.
6. Return at most the requested limit and preserve the policy/contract versions.

No opaque score, inferred preference, sensitive attribute, or private conversation
content may enter the decision. Recommendations are advisory; authorization and
business invariants remain in the owning services.

## Gate criteria

Implementation may begin only after all of these are evidenced by the controller:

- Identity, Profile, and Opportunity/Marketplace contracts are published with owner,
  revision, auth semantics, error semantics, and freshness/consistency behavior.
- A real authenticated session is used; unrelated Firebase projects and silent test
  fixtures are prohibited.
- Positive and negative eligibility cases prove every hard predicate, including
  private/disabled profiles, closed opportunities, mismatched subject/grade,
  unavailable time, incompatible mode, rate, and location.
- Repeated identical snapshots produce identical ordering and reason codes.
- Source outage, stale revision, and partial response behavior fail closed and are
  observable; no fallback silently fabricates recommendations.
- Privacy review confirms that no private messaging content or sensitive attribute is
  read, stored, or emitted.
- Provider decision is explicit. The v1 baseline must run without a paid provider;
  any later provider is optional, replaceable, and separately approved.
- Web and Android clients consume the same versioned contract and show the evidence
  fields without inventing client-side eligibility.

The baseline returns `503 MATCHING_DEPENDENCY_UNAVAILABLE` when Marketplace or Search
cannot be reached or is not configured. It filters only subject/grade capability,
visible profile, and delivery mode fields actually returned by Search, and sorts by
tutor UUID. It does not claim availability/timezone matching when those fields are
missing and exposes `unavailableReasons` in the response.
