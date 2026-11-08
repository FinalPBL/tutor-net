"""Offline input validation only. Never connects to or mutates a host/cluster."""
import argparse
import ipaddress
import json
import re
from urllib.parse import urlsplit


def validate(data):
    issues = []
    def check(field, valid):
        if not valid:
            issues.append(field)
    check('active_profiles', data.get('active_profiles', []) in ([], ['production']))
    check('k3s_version', bool(re.fullmatch(r'v\d+\.\d+\.\d+\+k3s\d+', str(data.get('k3s_version', '')))))
    check('image_digest', bool(re.fullmatch(r'ghcr\.io/finalpbl/tutor-net/api-gateway@sha256:[0-9a-f]{64}', str(data.get('image_digest', '')))))
    for field in ('vm2_private_ip', 'vm3_private_ip'):
        try:
            address = ipaddress.ip_address(data.get(field, ''))
            valid = address.is_private and not (address.is_loopback or address.is_link_local or address.is_unspecified or address.is_multicast)
        except ValueError:
            valid = False
        check(field, valid)
    for field in ('vm1_source_cidr', 'traefik_source_cidr', 'pod_cidr', 'service_cidr'):
        try:
            network = ipaddress.ip_network(data.get(field, ''), strict=True)
            valid = network.is_private and network.prefixlen > 0
        except ValueError:
            valid = False
        check(field, valid)
    host = data.get('vm3_redis_host', '')
    check('vm3_redis_host', isinstance(host, str) and bool(re.fullmatch(r'[a-z0-9-]+(?:\.[a-z0-9-]+)+', host))
          and not host.endswith(('.invalid', '.svc.cluster.local', '.localhost')))
    port = data.get('vm3_redis_port')
    check('vm3_redis_port', type(port) is int and 1 <= port <= 65535)
    for field in ('identity_issuer', 'identity_jwks'):
        try:
            url = urlsplit(data.get(field, ''))
            valid = url.scheme == 'https' and url.hostname and not url.hostname.endswith('.invalid') and not url.username and not url.fragment
        except (ValueError, TypeError):
            valid = False
        check(field, valid)
    check('identity_audience', isinstance(data.get('identity_audience'), str) and bool(data['identity_audience'].strip()))
    origins = data.get('frontend_origins')
    check('frontend_origins', isinstance(origins, list) and bool(origins) and all(
        isinstance(o, str) and o.startswith('https://') and urlsplit(o).netloc and not urlsplit(o).path and '*' not in o for o in origins))
    check('datastore', data.get('datastore') in ('sqlite', 'embedded-etcd', 'external'))
    free = data.get('storage_free_gib')
    check('storage_free_gib', type(free) in (int, float) and free >= 75)
    for field in ('redis_tls', 'backup_restore_verified', 'tailscale_grants_approved', 'h3_local_path_ready',
                  'secrets_provisioned', 'backend_bypass_closed', 'tls_hop_contract_approved', 'phase2_authorized'):
        check(field, data.get(field) is True)
    return issues


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('inputs', help='owner-supplied non-secret JSON input record')
    args = parser.parse_args()
    try:
        with open(args.inputs, encoding='utf-8') as stream:
            data = json.load(stream)
        if not isinstance(data, dict):
            raise ValueError('input must be an object')
        issues = validate(data)
    except (OSError, ValueError, TypeError):
        print('BLOCKED: invalid input file (contents withheld)')
        raise SystemExit(2)
    print('BLOCKED: verify owner inputs: ' + ', '.join(issues) if issues else 'PASS: input shape only; live evidence still required')
    raise SystemExit(2 if issues else 0)
