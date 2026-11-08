# VM3 Stateful Ansible Contract

This directory is the Phase 1, validation-only contract for the VM3 stateful host.
It is not a deployment playbook and has not been applied to any host.

## Ownership decision

`docs/adr/0002-vm3-stateful-runtime-ownership.md` proposes Ansible-managed host services
and systemd as the sole VM3 source of truth after separate Phase 2 approval. VM2 K3s,
Argo CD, Traefik, frontend/backend workloads, and the Gateway remain VM2-owned. Argo
must not reconcile VM3 PostgreSQL, PgBouncer, Redis, Kafka, MinIO, mounts, or backups.
Compose files remain local/CI references.

## Safety defaults

- `vm3_apply_enabled: false` is mandatory in the checked-in example variables.
- Validation also rejects `vm3_apply_enabled: true` when both authorization flags
  are set, and rejects strings in place of the boolean. These flags cannot turn
  this package into a deployment tool. Future-readiness assertions retained in
  the role are draft requirements behind that rejection, not an apply path.
- `vm3_live_inventory_authorized: false` is mandatory until an owner-approved read-only
  runner supplies target identity and pinned host-key evidence.
- `preflight.yml` gathers sanitized Ansible facts only after explicit authorization.
- Preflight requires an approved expected hostname, excludes environment and
  executable local facts, suppresses raw fact output, and checks host identity
  before emitting the small sanitized projection. It is not run in Phase 1.
- `validate.yml` has no mutating tasks and never installs, formats, mounts, creates,
  enables, restarts, or reconfigures a service, database, topic, bucket, or disk.
- The systemd templates are uninstalled source artifacts. This Phase 1 package does not
  copy them to `/etc/systemd/system`, enable units, or restart anything.
- Kafka metadata and partition logs use separate persistent paths; no temporary or overlay
  storage is accepted. One VM broker/controller is single-node and not HA.
- No secrets, private keys, real addresses, DNS names, credentials, version pins, or
  artifact digests belong in this tree.

## Layout

- `inventories/vm3.yml.example`: alias-only example inventory.
- `group_vars/vm3.yml.example`: explicit unknowns and safe-off configuration.
- `playbooks/preflight.yml`: authorized read-only fact collection (it uses `gather_facts: false` and an explicit read-only `setup` task after the authorization assertion).
- `playbooks/validate.yml`: assertion-only configuration validation.
- `roles/vm3_validate/`: non-mutating safety assertions.
- `templates/systemd/`: future rendered unit templates; not installed in Phase 1.
- `tests/test_vm3_policy.py`: deterministic stdlib policy checks.
- `tests/test_vm3_contract.py`: YAML parsing, strict Jinja rendering, module
  allowlist and authorization regressions; requires PyYAML and Jinja2.
- `tests/verify_ansible.py`: syntax and repeated check/diff with a disposable
  local inventory; positive and negative authorization cases; no VM contact.
- `tests/verify_systemd.py`: render-only unit syntax checks on a POSIX controller;
  uses synthetic paths/users and a harmless fixture executable; installs nothing.

## Future operator commands

Run from this directory against a fixture or an approved private inventory only:

PowerShell (from the repository root):

```powershell
$env:ANSIBLE_CONFIG = (Resolve-Path infrastructure/ansible/vm3/ansible.cfg).Path
ansible-playbook --syntax-check infrastructure/ansible/vm3/playbooks/preflight.yml
ansible-playbook --syntax-check infrastructure/ansible/vm3/playbooks/validate.yml
ansible-lint infrastructure/ansible/vm3/playbooks infrastructure/ansible/vm3/roles
python -B -m unittest discover -s infrastructure/ansible/vm3/tests -v
```

POSIX CI equivalent (from the repository root):

```text
ANSIBLE_CONFIG=infrastructure/ansible/vm3/ansible.cfg ansible-playbook --syntax-check infrastructure/ansible/vm3/playbooks/preflight.yml
ANSIBLE_CONFIG=infrastructure/ansible/vm3/ansible.cfg ansible-playbook --syntax-check infrastructure/ansible/vm3/playbooks/validate.yml
ANSIBLE_CONFIG=infrastructure/ansible/vm3/ansible.cfg ansible-lint infrastructure/ansible/vm3/playbooks infrastructure/ansible/vm3/roles
python3 -B -m unittest discover -s infrastructure/ansible/vm3/tests -v
python3 infrastructure/ansible/vm3/tests/verify_ansible.py
python3 infrastructure/ansible/vm3/tests/verify_systemd.py
```

From the repository root, set `ANSIBLE_CONFIG=infrastructure/ansible/vm3/ansible.cfg`
(or the equivalent PowerShell environment assignment) before invoking the playbooks.

An eventual apply playbook is a separate approved change. These examples do not grant
host access or authorize Phase 2. Record unavailable tooling as `NOT_RUN`; do not convert
syntax success into live service or backup/restore evidence.

The systemd and Kafka templates are uninstalled drafts: null inputs deliberately
prevent a deployable rendered configuration. The Kafka properties cover topology
only, not a complete TLS/SASL/ACL or retention configuration. Version-specific
security configuration, non-root users, runtime/socket/log paths, notify support,
artifact pins and mount evidence require review before a separate apply package.
The MinIO service has write access only to its data path; credentials/configuration
remain read-only. Backup executable and schedule are unset; no backup code runs.

See [Phase 2 handoff](../../../docs/operations/vm3/phase2-handoff.md) and
[local verification](../../../docs/operations/vm3/phase1-verification.md).
