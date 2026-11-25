# CLAUDE.md — frontend/web

Follow [AGENTS.md](AGENTS.md) (architecture, API, integration rules and the docs map).
Workspace rules live in `../AGENTS.md` and `../../AGENTS.md`. This file adds only
session workflow notes and does not repeat those rules.

## Before you start

Read [docs/INTEGRATION_STATUS.md](docs/INTEGRATION_STATUS.md),
[docs/BACKEND_ISSUES.md](docs/BACKEND_ISSUES.md) and the
`docs/integration/<service>.md` file for the service you touch.

## Scope

- Write only inside `frontend/web/`. Backend, Gateway, contracts and infrastructure are
  read-only.
- Do not commit, push, merge, stash, reset or switch branches without explicit approval.
- Do not delete `contracts/proto/target/`, databases, Docker volumes or test data.

## Quality gates (run from `frontend/web/`)

```bash
npx eslint .
npx vite build
npx vitest run      # baseline: 2 known failures (filter-presentation, opportunity-regressions)
npm run test:e2e    # real Identity + Mailpit; see e2e/selenium/README.md
```

Never edit a test only to make it pass, and never report results you did not run.

## After a change

Update the integration docs listed in AGENTS.md whenever integration state, Backend
issues or test results change.
