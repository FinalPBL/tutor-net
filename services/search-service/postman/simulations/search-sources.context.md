# Search source simulation context

Purpose: run the real Search application against owner HTTP stand-ins, with real
PostgreSQL, Elasticsearch and Kafka. Local draft sources were expressly authorized
by the user; no mock is a claim that its owning service implements this contract.

| Route key | Owner represented | Source |
|---|---|---|
| profile | Profile | PROFILE |
| skills | Skill | SKILLS |
| availability | Scheduling | AVAILABILITY |
| reputation | Review | REPUTATION |
| opportunity | Marketplace | OPPORTUNITY |

Requests modeled: full export page with snapshotId and cursor; Profile public
snapshot by ID. Source-specific state stores fixtures, counters and fault controls.
Default unmodeled requests return 501, never a fabricated success. Source query
must match the selected owner. Simulation does not enforce real service JWT ACLs;
credential exchange remains a live integration gap.

`SearchServiceIT` resets and supplies full-fragment fixtures for each source, scans
Profile through multiple pages, updates a live revision while a delayed export is
in flight, injects 503, 502 HTML, timeout and repeated cursor, and checks source
request counters stay unchanged during 50 concurrent Search queries. Profile
compatibility fixtures cover BOTH mode, rates, public fields, hidden data and ID
mismatch. Delayed export fixtures are held constant during each scan; the mock does
not implement a production snapshot database.

Evidence: `target/test-logs/search-simulation.ndjson` for automatically owned runs;
`target/postman/run.log` for the real Search collection run;
`target/failsafe-reports/TEST-com.tutornet.search.feature.SearchServiceIT.xml` for
assertion results. Tokens are ephemeral and omitted from checked-in artifacts.
See `docs/search/verification.md` for observed results and remaining failure modes.

2026-11-06 dependency-patch verification: the existing `SearchServiceIT` scenarios
passed again (19 tests, zero failures/errors/skips) with Jackson 2.21.7/3.1.7 and
Tomcat 11.0.25. This revalidates the caller against these same draft stand-ins;
it adds no evidence of production owner compatibility or real JWT ACLs. Test
reports and simulation traffic remain at the evidence paths above.
