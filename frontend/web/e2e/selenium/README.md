# Selenium E2E — real Identity Service (no mocks)

Browser tests for login, registration, email verification and session handling against
the **real** Identity Service through the Vite dev proxy, with verification emails read
from **Mailpit**. Reuses the structure of the earlier mock-era suite (node:test runner,
fresh Chrome profile per test, per-test evidence, custom reporter); the mock assertions,
Excel data and API blocking were replaced by real-contract checks.

## Prerequisites

| Component | Requirement |
|---|---|
| Identity Service | running, `IDENTITY_AUTH_ENABLED=true`, `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result` |
| Mailpit | HTTP API on `http://localhost:58025` (SMTP target of Identity) |
| Vite dev server | `VITE_API_URL=http://localhost:8081 npx vite --port 5173 --strictPort` (dev proxy → Backend Base URL), **without** `VITE_ENABLE_AUTH_MOCKS=true` |
| Chrome | installed; Selenium Manager resolves the matching chromedriver (or set `CHROMEDRIVER_PATH`) |

## Run

```bash
npm run test:e2e                 # headless, all suites
npm run test:e2e -- --headed     # visible Chrome
npm run test:e2e -- --only=03    # one file (01-login, 02-register, 03-verification, 04-session)
```

Overrides: `E2E_BASE_URL`, `E2E_MAILPIT_URL` (local hosts only), `HEADLESS`, `CHROMEDRIVER_PATH`.

A preflight aborts the run (exit 2, no tests executed) unless the frontend answers, the
proxy reaches Identity (`400 VALIDATION_ERROR` probe), Mailpit answers and the served
`authMocks.js` does not have `VITE_ENABLE_AUTH_MOCKS=true`.

## Results / evidence

`test-results/selenium-e2e/RUN-<timestamp>/`:

- `SUMMARY.md` — table: ID, test case, expected, status, time, actual/error
- `results.json` — machine-readable results (statuses only from node:test events)
- `environment.json` — preflight, git HEAD/branch, Node version
- `evidence/<ID>.json` — expected, actual, observed `/api` traffic (method/path/status), final URL
- `screenshots/<ID>.png` — on failure only

Evidence is redacted before writing: JWTs, 43-char action/refresh tokens and password
values never reach disk. Failures are never retried away.

## Rate limits

Identity limits per client IP per minute: login/confirm 20, register/resend 5. Through
the proxy everything is 127.0.0.1, so `helpers/pacer.js` keeps the suite at
register/resend 4, login/confirm 15 per minute and waits for the next window when needed.
`VER-010` exhausts the resend window on purpose (429 behaviour). Identity also suppresses
a resend within 60 s of the previous email per account (`VER-011`).

## Data

Each run creates throwaway accounts `e2e-<runId>-<tag>@example.test` in the local
Identity database. Nothing is cleaned up automatically.
