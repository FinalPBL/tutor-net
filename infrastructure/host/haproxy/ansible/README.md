# HAProxy Ansible Role

This directory contains the Phase 1 Ansible automation for the VM1 edge
HAProxy host. The playbook targets the inventory group `vm1_edge` and applies
the `haproxy` role.

## Role scope

The role is intentionally limited to HAProxy **package, configuration, and
service** management:

- install or manage the HAProxy package;
- render and install the HAProxy configuration; and
- enable/reload the HAProxy service after successful validation.

It does **not** manage or change the firewall, Netplan, NICs, routes, SSH,
Tailscale, or Kubernetes. Those concerns are outside this role's authorization
boundary.

## Configuration source and variables

The configuration is rendered from the repository template:

```text
infrastructure/host/haproxy/haproxy.cfg
```

The template requires HAProxy tuning/bind values and the VM2 Traefik endpoint
values, including the HTTP and HTTPS backend host and port variables
(`haproxy_traefik_http_host`, `haproxy_traefik_http_port`,
`haproxy_traefik_https_host`, and `haproxy_traefik_https_port`). Supply these
values through the inventory or group variables used for the target
(`inventory`/`group_vars`); do not commit real endpoints, credentials, secrets,
or environment-specific values to this repository. The example inventory is a
placeholder for offline checks only.

## Validation modes and boundary

The parent `infrastructure/host/haproxy/haproxy.cfg` file is an unrendered
Jinja template. Never pass that source file directly to `haproxy -c`; the
HAProxy parser must receive a fully rendered staged configuration.

From this Ansible directory, syntax-check is **offline/static**:

```bash
ansible-playbook -i <approved-inventory> site.yml --syntax-check
```

`--check --diff` is a **target-connected dry run**. It requires an approved,
reachable inventory and approved endpoint/tuning variables; it is not an
offline test. `inventory.example.yml` contains a placeholder identity and is
non-runnable.

Only a fully rendered staged configuration may be checked with HAProxy:

```bash
haproxy -c -f <fully-rendered-staged-config>
```

Mark this check `NOT_RUN` when the HAProxy binary or rendered staged file is
unavailable. If Ansible, the approved inventory, required variables, or other
validation tools are unavailable, report `NOT_RUN` or `UNKNOWN` as applicable;
do not infer a pass from an unavailable check.

The role checks that host values are nonempty, ports are integers in the
1–65535 range, and Ansible's `template` task validates the rendered syntax.
Those checks do not establish host-name grammar, VM identity, DNS resolution,
network reachability, VM2 acceptance of the endpoint, or application health;
all remain `UNKNOWN` until separately evidenced.

## Change safety and service behavior

The package name is deliberately configurable but no version is silently
selected by this repository. Phase 2 must record the approved distribution,
package version, repository provenance, and compatibility review before
installation. Do not use an unpinned external package source.

Configuration deployment must preserve a backup of the existing HAProxy
configuration before replacing it. The rendered configuration is validated
before activation. If validation fails, the existing configuration remains in
place and no reload occurs. After a successful validation and change, the
service is gracefully reloaded rather than hard-restarted; a no-change check
must not reload the service. No network, firewall, route, or SSH changes are
performed by this role.

## Authorization boundary

Phase 1 is offline/planning and validation only. **Phase 2 is
`NOT_AUTHORIZED`**: no remote execution, SSH connection, live host mutation, or
operator deployment is permitted in Phase 1. Running the commands above does
not authorize applying the playbook to VM1 or VM2.
