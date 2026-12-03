# Gitleaks fixture dispositions

Date: 2026-12-04. Scanner: Gitleaks 8.28.0, pinned by `.github/workflows/security.yml`.
Findings were inspected with redaction enabled; no matched values are included here.

The exact fixture-only fingerprints in the root `.gitleaksignore` are bounded by commit, path,
rule, and line. This is not a path-wide or rule-wide exclusion. The historical `private-key`
findings for `MessagingFlowIT` are included only after source-history review verified that both
commits generate a fresh RSA key at runtime, write it to a temporary test file, and register
`deleteOnExit()`; no literal credential exists.

| Rule and historical location | Classification and source disposition |
| --- | --- |
| `generic-api-key` — `frontend/web/tests/fixtures/account-menu-browser.jsx:16`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | Historical browser fixture marker; test-only synthetic session fixture. |
| `generic-api-key` — `frontend/web/tests/onboarding.test.jsx:11`, commit `8e341f2ed210f1090fea68de41966df0d16b0397` | Historical test-only marker; no production authentication code. |
| `generic-api-key` — `infrastructure/local/awsr/ministack-api-tests.yaml:7,13`, commits `56d658a0337c41e50a986a22ab7bc302a61cc712` and `3a199045d157090319900c78d393fb993590ad8f` | Simulated service-type label, not a credential. |
| `private-key` — `services/messaging-service/src/test/java/com/tutornet/messaging/MessagingFlowIT.java:253`, commits `c3ecc109de9b64f05a88094fbc3fa7fc5fb0854a` and `78bcf503b2c0349e15f591d38d0888184b850e9f` | **VERIFIED-SYNTHETIC.** Test-only RSA 2048 key generated at runtime, Base64 encoded, written to temporary Firebase JSON, and scheduled with `deleteOnExit()`. No literal private-key value exists. |
| `generic-api-key` — `frontend/app/.idea/planningMode.xml:6`, commit `643079c0730d6d0780c0fb36db8608646f88910d` | IDE planning-state fixture with no credential value. |

The exact Gitleaks CI command and scan remain enabled. Current-tree and full-history results are
reported separately because they cover different repository states.
