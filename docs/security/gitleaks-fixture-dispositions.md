# Gitleaks fixture dispositions

Date: 2026-12-03. Scanner: Gitleaks 8.28.0, pinned by `.github/workflows/security.yml`.
The CI baseline for PR #94 reported five current-tree matches; a full-history scan on the
same `dev` source reported nine fingerprints. Findings were inspected with redaction enabled;
no matched values are included here.

The exact fixture-only fingerprints in the root `.gitleaksignore` are bounded by commit, path,
rule, and line. This is not a path-wide or rule-wide exclusion. The historical `private-key`
findings for `MessagingFlowIT` are included only after source-history review verified that both
commits generate a fresh RSA key at runtime, write it to a temporary test file, and register
`deleteOnExit()`; no literal credential exists. Current source was also changed to avoid
reproducing other scanner patterns:

One earlier version of this disposition table itself matched `generic-api-key` on the
simulated service-type explanation above. The current wording no longer reproduces that
pattern; its historical document fingerprint is separately listed as an exact disposition.

| Rule and historical location | Classification and source disposition |
| --- | --- |
| `generic-api-key` — `frontend/web/tests/fixtures/account-menu-browser.jsx:16`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | Historical browser fixture marker did not decode to a user subject, so Profile/Identity reads were skipped. The current fixture constructs a synthetic token at runtime with a UUID subject and does not contain a scanner-triggering token literal. The browser regression requires Profile reads, and the fixture records Identity/Profile requests. |
| `generic-api-key` — `frontend/web/tests/onboarding.test.jsx:11`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | Historical test-only token literal replaced with a benign synthetic marker; no production authentication code is changed. |
| `generic-api-key` — `infrastructure/local/awsr/ministack-api-tests.yaml:7,13`, commits `56d658a0337c41e50a986a22ab7bc302a61cc712` and `3a199045d157090319900c78d393fb993590ad8f` | The `api` field's `s3-compatible` value names the simulated service type, not a credential. No consumer of this planning YAML was found; labels now use `service`. |
| `private-key` — `services/messaging-service/src/test/java/com/tutornet/messaging/MessagingFlowIT.java:253`, commits `c3ecc109de9b64f05a88094fbc3fa7fc5fb0854a` and `78bcf503b2c0349e15f591d38d0888184b850e9f` | **VERIFIED-SYNTHETIC.** Both historical commits use the test-only `throwawayServiceAccount()` helper: RSA 2048 key material is generated at runtime, Base64 encoded, written to a temporary Firebase JSON file, and scheduled with `deleteOnExit()`. No literal private-key value exists. The two exact commit/path/rule/line fingerprints are narrowly suppressed; no path-wide or rule-wide suppression is used. |
| `generic-api-key` — `frontend/app/.idea/planningMode.xml:6`, merge commit `635e1a0e722ed6e2a7eb4650aebf255adc8b1da6` | **A1-PROV-01 OPEN.** Historical finding disposition is unverified. The tuple attributed to `643079c0730d6d0780c0fb36db8608646f88910d` is separate evidence: it is an IDE planning-state map entry with a boolean value. The later file removal does not establish the exact source provenance or justify suppressing the `635e…` fingerprint. |

The exact Gitleaks CI command and scan remain enabled. Current-tree and full-history results must
be reported separately because they cover different repository states.
