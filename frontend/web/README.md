# React + Vite

This template provides a minimal setup to get React working in Vite with HMR and some ESLint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the ESLint configuration

If you are developing a production application, we recommend using TypeScript with type-aware lint rules enabled. Check out the [TS template](https://github.com/vitejs/vite/tree/main/packages/create-vite/template-react-ts) for information on how to integrate TypeScript and [`typescript-eslint`](https://typescript-eslint.io) in your project.

## Browser telemetry

Client-log telemetry is disabled by default. Enable it explicitly with
`VITE_ENABLE_CLIENT_TELEMETRY=true` only after the Gateway route and backend
client-log capability are enabled for the target environment. Events are sent
to the committed `POST /api/v1/client-logs/batch` contract and are bounded and
sanitized in the browser before transmission.

## UI freeze and handoff

UI-09 is frozen on `integration/fe-social-pr93` in the `tutor-net-fe-social` worktree.
See [UI Freeze](docs/UI_FREEZE.md) and [Claude Code handoff](docs/CLAUDE_CODE_HANDOFF.md)
for exact source checkpoints, acceptance limits, Backend gaps and the integration boundary.
