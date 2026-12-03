# Gitleaks fixture dispositions

Date: 2026-12-03. Scanner: Gitleaks 8.28.0, pinned by `.github/workflows/security.yml`.
The CI baseline for PR #94 reported five current-tree matches; a full-history scan on the
same `dev` source reported nine fingerprints. Findings were inspected with redaction enabled;
no matched values are included here.

The eight exact fixture-only fingerprints in the root `.gitleaksignore` are bounded by
commit, path, rule, and line. This is not a path-wide or rule-wide exclusion. Current source
was also changed to avoid reproducing those scanner patterns:

One earlier version of this disposition table itself matched `generic-api-key` on the
simulated service-type explanation above. The current wording no longer reproduces that
pattern; its historical document fingerprint is separately listed as an exact disposition.

| Rule and historical location | Classification and source disposition |
| --- | --- |
| `generic-api-key` — `frontend/web/tests/fixtures/account-menu-browser.jsx:16`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | Browser test fixture; opaque session marker is stored and checked for preservation. The app does not decode it. |
| `generic-api-key` — `frontend/web/tests/onboarding.test.jsx:11`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | In-memory authentication test fixture; replaced with a short synthetic session marker. |
| `generic-api-key` — `infrastructure/local/awsr/ministack-api-tests.yaml:7,13`, commits `56d658a0337c41e50a986a22ab7bc302a61cc712` and `3a199045d157090319900c78d393fb993590ad8f` | The `api` field's `s3-compatible` value names the simulated service type, not a credential. No consumer of this planning YAML was found; labels now use `service`. |
| `private-key` — `services/messaging-service/src/test/java/com/tutornet/messaging/MessagingFlowIT.java:253`, commits `c3ecc109de9b64f05a88094fbc3fa7fc5fb0854a` and `78bcf503b2c0349e15f591d38d0888184b850e9f` | Test generates an RSA key pair in memory and formats its private key for a local test server. No key material is checked in; the PEM marker literals are now split so scanners do not mistake them for a stored key. |

## Unresolved history finding

The full-history scan also reports `generic-api-key` at
`frontend/app/.idea/planningMode.xml:6`, commit `643079c0730d6d0780c0fb36db8608646f88910d`.
That file is absent from current `dev`. Its map key has no verified test-fixture provenance, so
this occurrence is intentionally not added to `.gitleaksignore`. The repository already has an
older ignore entry for a different fingerprint from the same IDE file; it is unchanged here.
Owner classification is required. If the historical value was a real credential, the Owner
must arrange rotation; this change does not rewrite history or handle credentials.

The exact Gitleaks CI command and scan remain enabled. Current-tree and full-history results must
be reported separately because they cover different repository states.
