"""Offline OPS2 source gate. Helm consumes pre-fetched chart archives only."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import yaml
import jsonschema

ROOT = Path(__file__).resolve().parents[4]
BASE = ROOT / 'infrastructure/kubernetes'


class UniqueLoader(yaml.SafeLoader):
    pass


def mapping(loader, node):
    result = {}
    for key, value in node.value:
        name = loader.construct_object(key)
        if name in result:
            raise ValueError('duplicate YAML key: ' + str(name))
        result[name] = loader.construct_object(value)
    return result


UniqueLoader.add_constructor(yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG, mapping)


def documents(text):
    return [d for d in yaml.load_all(text, Loader=UniqueLoader) if d is not None]


def run(*args):
    return subprocess.run(args, cwd=ROOT, check=True, capture_output=True, text=True, encoding='utf-8').stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--helm', required=True)
    parser.add_argument('--charts', type=Path, required=True)
    args = parser.parse_args()
    files = list((BASE/'ops2').rglob('*.yaml')) + [ROOT/'gateway/api-gateway/src/main/resources/application.yaml']
    for path in files:
        documents(path.read_text(encoding='utf-8'))
    print(f'PASS: {len(files)} OPS2 YAML files parsed, duplicate keys rejected')

    rendered = {}
    for target in ('.', 'ops2/gateway', 'ops2/gitops', 'observability'):
        rendered[target] = documents(run('kubectl', 'kustomize', str(BASE/target)))
        print(f'PASS: offline Kustomize {target}, {len(rendered[target])} resources')
    children = [d for d in rendered['.'] if d['kind'] == 'Application']
    assert len(children) == 6, 'H3 child count changed'
    for app in children + [d for d in rendered['ops2/gitops'] if d['kind'] == 'Application']:
        assert 'automated' not in app['spec'].get('syncPolicy', {}), 'automated child sync'
        assert not app['metadata'].get('finalizers'), 'deletion cascade enabled'
    assert not any(d['kind'] == 'Deployment' and d['metadata']['name'] == 'api-gateway' for d in rendered['.'])
    workload = next(d for d in rendered['ops2/gateway'] if d['kind'] == 'Deployment')
    assert workload['spec']['replicas'] == 0
    pod = workload['spec']['template']['spec']
    assert pod['automountServiceAccountToken'] is False
    assert pod['securityContext']['runAsNonRoot'] is True
    container = pod['containers'][0]
    assert container['securityContext']['capabilities']['drop'] == ['ALL']
    assert container['securityContext']['readOnlyRootFilesystem'] is True
    assert all(k in container for k in ('resources', 'startupProbe', 'livenessProbe', 'readinessProbe'))
    assert not any(d['kind'] in ('PersistentVolumeClaim', 'StatefulSet', 'RoleBinding', 'ClusterRoleBinding', 'Secret') for d in rendered['ops2/gateway'])
    assert next(d for d in rendered['ops2/gateway'] if d['kind'] == 'Service')['spec']['type'] == 'ClusterIP'
    policies = [d for d in rendered['ops2/gateway'] if d['kind'] == 'NetworkPolicy']
    assert any(d['spec'].get('policyTypes') == ['Ingress', 'Egress'] and not d['spec'].get('ingress') and not d['spec'].get('egress') for d in policies)
    assert all('ipBlock' not in str(d) for d in policies), 'unverified external endpoints'
    assert 'secretKeyRef' in str(container['env']) and not any(e.get('value') for e in container['env'] if e['name'] != 'SPRING_CONFIG_ADDITIONAL_LOCATION')
    print('PASS: sync interlocks, RBAC absence, probes, secrets, resource/security and network isolation')

    charts = (
        ('traefik', '41.6.0', 'platform/traefik/values.yaml', 'ingress'),
        ('argo-cd', '10.9.4', 'platform/argocd/values.yaml', 'argocd'),
        ('tailscale-operator', '1.104.4', 'ops2/tailscale/values.yaml', 'tailscale'))
    for name, version, values, namespace in charts:
        archives = list(args.charts.glob(f'{name}-{version}*.tgz'))
        assert len(archives) == 1, f'exactly one {name} archive required'
        archive = archives[0]
        lock = json.loads((BASE/'ops2/charts.lock.json').read_text())[name]
        assert lock['version'] == version and lock['sha256'] == hashlib.sha256(archive.read_bytes()).hexdigest(), 'chart checksum mismatch'
        run(args.helm, 'lint', str(archive), '-f', str(BASE/values))
        output = documents(run(args.helm, 'template', name, str(archive), '--namespace', namespace, '--include-crds', '-f', str(BASE/values)))
        if name == 'tailscale-operator':
            assert any(d['kind'] == 'IngressClass' and d['metadata']['name'] == 'tailscale' for d in output)
            crd = next(d for d in output if d['kind'] == 'CustomResourceDefinition' and d['metadata']['name'] == 'proxygroups.tailscale.com')
            schema = next(v['schema']['openAPIV3Schema'] for v in crd['spec']['versions'] if v['name'] == 'v1alpha1' and v['served'])
            proxy = next(d for d in rendered['observability'] if d['kind'] == 'ProxyGroup')
            jsonschema.validate(proxy, schema)
            for d in rendered['observability']:
                if d['kind'] == 'Ingress':
                    assert d['spec']['ingressClassName'] == 'tailscale'
                    assert not any('funnel' in str(k).lower() for k in d['metadata'].get('annotations', {}))
            assert not any(d['kind'] == 'Secret' and d['metadata']['name'] == 'operator-oauth' for d in output)
        print(f'PASS: offline Helm lint/template {name} {version}; sha256={hashlib.sha256(archive.read_bytes()).hexdigest()}')
    print('PASS: H3 ProxyGroup validates against chart CRD; Tailnet-only Ingress and external OAuth Secret')


if __name__ == '__main__':
    main()
