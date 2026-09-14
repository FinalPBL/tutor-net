# tooling/

This directory contains **development tooling** — automation, configuration, and
assets that support the development process but are **not** product runtime code.

---

## Development Tooling ≠ Product Runtime

| Tooling (this directory) | Product Runtime |
|---|---|
| Harness project pack | Business microservices |
| IDE configuration | API Gateway |
| Scripts | Infrastructure stacks |
| Development automation | Deployed containers |

---

## Contents

### tutor-net-harness-project-pack/

> **Note:** This harness project pack is currently at repository root
> (`D:\tutor-net\tutor-net-harness-project-pack`).
>
> Per its own `README-APPLY.md`, it **should be installed outside the product repository**:
> ```
> C:\Users\<you>\.ai-dev-stack\projects\tutor-net-backend
> ```
>
> It is currently committed to the repository as a convenience but belongs externally.
>
> **Logical role:** `tooling/harness-project-pack/` (DEV-TEAM AI harness profile)
>
> **Physical move:** DEFERRED — moving it would change its relative path reference in
> any tooling that loads it from the repository. Document and defer to a separate task.

The harness project pack contains:
- `project.yml` — project profile and AI agent authority boundaries
- `context/` — stable project decisions and conventions for AI agents
- `skills/` — role-specific action rules for AI agents
- `manifest.json` — pack integrity manifest

---

## Future Tooling

Future tooling that may live here:
- Shared development environment setup scripts
- Code generation configuration
- Static analysis configuration shared across services
- Developer experience automation

Development tooling created here must:
- Be clearly documented
- Not contain business code
- Not be deployed as a runtime service
