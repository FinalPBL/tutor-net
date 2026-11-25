# HAProxy contract tests

These files are static, offline contract artifacts for the VM1 HAProxy baseline. The suite reads the parent `haproxy.cfg` and nearby Markdown documentation; it does not open sockets, send requests, or make live-environment claims.

## Run

From `infrastructure/host/haproxy`:

```bash
python -m unittest discover -s tests -p 'test_*.py'
```

The test suite uses only the Python standard library. Optional `haproxy -c` and Ansible syntax checks are **NOT_RUN** when the respective tools are unavailable. No live request claims are made; request-matrix cases remain **NOT_RUN** or **UNKNOWN** until an authorized Phase 2 exercise supplies evidence.

## Baseline boundary

The current configuration is an L4 TCP passthrough with TCP listeners on ports 80 and 443 and TCP health checks for operator-supplied Traefik upstream variables. Git NodePort values are not used as defaults, and live endpoints remain UNKNOWN. It does not terminate TLS, inspect HTTP status codes, rewrite headers, or define HTTP application behavior. Those behaviors remain owned by downstream components or unresolved by the Phase 1 evidence.

## Verification ledger

These entries record current evidence; this is not a claim of pass.

- `python -m unittest discover -s tests -p 'test_*.py'` = **PASS** locally (17 tests).
- `ansible-playbook -i <approved-inventory> site.yml --syntax-check` = **NOT_RUN** because no approved inventory/tool evidence.
- `haproxy -c -f <fully-rendered-staged-config>` = **NOT_RUN** because no approved rendered VM2 values/binary evidence.
- Live HTTP/HTTPS/TLS/WebSocket/SSE = **NOT_RUN/UNKNOWN**; Phase 2 = **NOT_AUTHORIZED**.
