# VM3 Phase 1 source verification

Verified on 2026-11-07 against fetched `origin/dev`
`37c33edead010230f7f013687eadc7a2555893d8`.
Branch: `task/ops-vm3-stateful-delivery`; worktree: `D:/tutor-net-ops-vm3-delivery`.

`SOURCE_VALIDATED=true`, `CONFIG_READY=false`, `LIVE_VERIFIED=false`.
Source validation covers this assertion-only package and draft contracts. It
neither selects deployable runtime settings nor proves a running service.

## Recovery and scope

The original `D:/tutor-net-ops-vm3-stateful` branch `task/ops-vm3-stateful`
remains at `30ff63d312cf294e9273abd2da4b2234ea1a49fc`, with all its tracked,
staged and untracked WIP preserved. It was not merged, rebased, reset or stashed.
A new delivery worktree was created directly from latest dev (one H3 commit
ahead of the old base). Twenty-six verified OPS3 source files were copied to
previously absent destinations, hash-matched before editing, then reconciled.
No unique OPS3 commits existed; no rebase was needed.

Excluded from transfer: `.dev-team/evidence/gates-latest.json`, golden-template
code/tests/docs, OPS2 `docs/ops/` and Gateway ADR, generated `__pycache__`, and
broad shared/Kubernetes documentation rewrites containing other ownership work.
Original versions remain in the original worktree. Shared index links were
added surgically; the current H3 text and VM2 telemetry PVCs were retained.

## Results

| Check | Result and scope |
|---|---|
| Python policy/contract suite | PASS: 16 tests; YAML parse/duplicate keys, StrictUndefined Jinja rendering, module allowlist, authorization and ownership rules. |
| Ansible syntax | PASS: both playbooks using ansible-core 2.19.4 on WSL Ubuntu/Python 3.12.3. |
| Local check/diff | PASS: validation twice, changed=0 each time, with a disposable local-only inventory. This proves assertion-only repeatability, not runtime deployment idempotence. |
| Negative authorization | PASS: boolean apply=true and string apply='false' rejected even with both authorization flags true; unauthorized preflight stopped before fact collection. Expected negative exit codes are passing safety tests. |
| systemd syntax | PASS: seven Jinja-rendered fixture units through systemd-analyze verify; synthetic user/paths/schedule and harmless executable, no install/start. |
| Existing Kustomize tree | PASS: kubectl kustomize infrastructure/kubernetes; no VM3 resources or H3 changes. |
| Scoped secret scan | PASS: private-key headers, credential URLs and literal credential patterns across all 33 delivery files, including untracked source. Limited static coverage, not a dedicated scanner. |
| Destructive-operation review | PASS: executable playbooks permit only assert/debug and authorized restricted setup; fixture scripts run fixed local syntax/check commands. No disk/volume/database/Kafka/bucket mutation, firewall apply, forced restart or backup overwrite executable introduced. |
| Whitespace | PASS: tracked git diff --check plus separate checks for all new files; no generated files included. |
| Latest dev integration | PASS: refreshed origin/dev remains the SHA above; no additional integration required. |
| Ansible lint | NOT RUN: unavailable; no lint stack installed. |
| Gitleaks/supply-chain scanner | NOT RUN locally: unavailable. Repository security CI remains unverified until a PR exists and finishes. No runtime dependency, plugin or artifact version was added. |
| Service-native config parsers / Compose validation | NOT RUN: no complete version-selected runtime configs or VM3 Compose stack are introduced. Draft templates are not installable runtime configuration. |
| Trusted global gate profile | NOT APPLICABLE to VM3: controller list detects android-gradle; its Gradle build is not infrastructure verification. The existing tracked old gate JSON is not this session's evidence. |
| Live services, connectivity, backups/restores | NOT RUN: Phase 2 prohibited in this session. Version pins, mounts, endpoints, TLS/SASL/ACL details, pool sizing, backup target/retention/RPO/RTO and runtime owner reconciliation require operator evidence. |

Windows test dependencies already present: PyYAML 6.0.3 and Jinja2 3.1.6.
Ansible-core 2.19.4 and its small pure-Python helper dependencies were downloaded
into temporary tooling directories only, not installed on a VM or committed.

## Reproduce

From the repository root, with PyYAML/Jinja2 available:

```text
python -B -m unittest discover -s infrastructure/ansible/vm3/tests -v
```

On a POSIX Ansible controller (including WSL), from the same checkout:

```text
python3 infrastructure/ansible/vm3/tests/verify_ansible.py
python3 infrastructure/ansible/vm3/tests/verify_systemd.py
kubectl kustomize infrastructure/kubernetes
git diff --check
```

The fixture runner supplies an explicit temporary local inventory and loads
example variables itself. It accepts no remote target. Do not replace that
inventory with a VM to reproduce these Phase 1 tests. Native lint, binary config
validation and service smoke/restore testing remain separate checks.

Fact gathering excludes environment and executable local facts, following
[Ansible setup subset guidance](https://docs.ansible.com/projects/ansible/latest/collections/ansible/builtin/setup_module.html).
Kafka topology property names are checked against the
[Kafka 4.1 broker configuration reference](https://kafka.apache.org/41/configuration/broker-configs/),
matching the GIT local reference only; no VM3 version is selected.

## Exact delivery allowlist

Every path below is OPS3 source/docs or its discovery index. No H1/H2/H3/OPS1/OPS2
implementation, business source, Gateway, Kubernetes manifests or workflow changes
are included.

```text
docs/adr/0002-vm3-stateful-runtime-ownership.md
docs/adr/README.md
docs/operations/README.md
docs/operations/vm3/backup-restore-runbook.md
docs/operations/vm3/external-services-contract.md
docs/operations/vm3/inventory-evidence.md
docs/operations/vm3/kafka-decision.md
docs/operations/vm3/kafka-readiness-matrix.md
docs/operations/vm3/phase1-verification.md
docs/operations/vm3/phase2-handoff.md
docs/operations/vm3/postgresql-pgbouncer-runbook.md
docs/operations/vm3/redis-minio-runbook.md
infrastructure/README.md
infrastructure/ansible/vm3/README.md
infrastructure/ansible/vm3/ansible.cfg
infrastructure/ansible/vm3/group_vars/vm3.yml.example
infrastructure/ansible/vm3/inventories/vm3.yml.example
infrastructure/ansible/vm3/playbooks/preflight.yml
infrastructure/ansible/vm3/playbooks/validate.yml
infrastructure/ansible/vm3/roles/vm3_validate/defaults/main.yml
infrastructure/ansible/vm3/roles/vm3_validate/tasks/main.yml
infrastructure/ansible/vm3/templates/kafka/server.properties.j2
infrastructure/ansible/vm3/templates/systemd/kafka.service.j2
infrastructure/ansible/vm3/templates/systemd/minio.service.j2
infrastructure/ansible/vm3/templates/systemd/pgbouncer.service.j2
infrastructure/ansible/vm3/templates/systemd/postgresql.service.j2
infrastructure/ansible/vm3/templates/systemd/redis.service.j2
infrastructure/ansible/vm3/templates/systemd/vm3-backup.service.j2
infrastructure/ansible/vm3/templates/systemd/vm3-backup.timer.j2
infrastructure/ansible/vm3/tests/test_vm3_contract.py
infrastructure/ansible/vm3/tests/test_vm3_policy.py
infrastructure/ansible/vm3/tests/verify_ansible.py
infrastructure/ansible/vm3/tests/verify_systemd.py
```

## Delivery and runtime gate

Use the trusted SCM controller with this delivery worktree and explicit paths
only. Its doctor/status recognizes the delivery branch; its default baseBranch
is main, so do not use its start command for this dev-based delivery. Commit and
push support exists; the controller does not implement PR creation and no GitHub
CLI or connected approved PR tool is available. Do not bypass that missing
capability or claim a PR/CI success. A human can create one Draft PR from the
validated delivery branch to dev, attaching this evidence and the runtime gaps.

No merge is authorized. Phase 1 rollback is a reviewed Git revert, never data
rollback. The next runtime step is owner-supplied sanitized inventory and approval
using [the Phase 2 handoff](phase2-handoff.md); live access remains unauthorized.
