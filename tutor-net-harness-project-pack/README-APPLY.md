# Tutor Net Harness Project Pack

This folder is **not product source code**.

Install it outside the Tutor Net Git repository, for example:

    C:\Users\<you>\.ai-dev-stack\projects\tutor-net-backend

Do not copy this pack into:

    D:\Projects\tutor-net-backend

The product repository should contain only product source, tests, migrations,
build/deployment files, legal files, and genuine developer documentation.

## Pack contents

- `project.yml`: project profile and authority boundaries
- `context/`: stable project decisions and conventions
- `skills/`: role-usable action rules
- `requirements/`: external task/OpenSpec-style working area
- `evidence/`: external Harness evidence
- `workspace/`: temporary control-plane state
- `manifest.json`: pack integrity manifest

## Intended Harness load order

1. `project.yml`
2. relevant context documents
3. role-relevant skills
4. Serena for current code truth
5. task requirements
6. trusted gates/SCM for final verification

This bundle does not by itself modify DeepSeek Harness configuration. The
Harness bootstrap/project loader should map the external profile and skill
directories into the existing skill registry/session context.
