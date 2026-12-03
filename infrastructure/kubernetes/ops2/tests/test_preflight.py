import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).parents[1] / 'preflight.py'


class PreflightTest(unittest.TestCase):
    def test_complete_synthetic_record_passes_and_fixture_profile_is_blocked(self):
        spec = importlib.util.spec_from_file_location('preflight', SCRIPT)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        data = dict(k3s_version='v1.34.1+k3s1',
                    image_digest='ghcr.io/finalpbl/tutor-net/api-gateway@sha256:' + 'a' * 64,
                    vm2_private_ip='10.20.0.2', vm3_private_ip='10.20.0.3',
                    vm1_source_cidr='10.21.0.1/32', traefik_source_cidr='10.42.0.0/16',
                    pod_cidr='10.42.0.0/16', service_cidr='10.43.0.0/16',
                    vm3_redis_host='redis.example.test', vm3_redis_port=6380,
                    identity_issuer='https://identity.example.test', identity_jwks='https://identity.example.test/jwks',
                    identity_audience='gateway', frontend_origins=['https://frontend.example.test'],
                    datastore='sqlite', storage_free_gib=75)
        for field in ('redis_tls', 'backup_restore_verified', 'tailscale_grants_approved', 'h3_local_path_ready',
                      'secrets_provisioned', 'backend_bypass_closed', 'tls_hop_contract_approved', 'phase2_authorized'):
            data[field] = True
        self.assertEqual([], module.validate(data))
        data['active_profiles'] = ['local-test']
        self.assertIn('active_profiles', module.validate(data))

    def test_missing_runtime_inputs_are_reported_without_deployment(self):
        self.assertTrue(SCRIPT.exists(), 'offline activation preflight must exist')
        spec = importlib.util.spec_from_file_location('preflight', SCRIPT)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        issues = module.validate({})
        self.assertIn('k3s_version', issues)
        self.assertIn('image_digest', issues)
        self.assertIn('vm3_redis_host', issues)

    def test_unsafe_inputs_never_pass(self):
        self.assertTrue(SCRIPT.exists(), 'offline activation preflight must exist')
        spec = importlib.util.spec_from_file_location('preflight', SCRIPT)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        data = dict(k3s_version='latest', image_digest='image:latest', vm3_redis_host='localhost',
                    vm3_redis_port=0, redis_tls=False, storage_free_gib=54, phase2_authorized=False)
        issues = module.validate(data)
        for field in ('k3s_version', 'image_digest', 'vm3_redis_host', 'vm3_redis_port',
                      'redis_tls', 'storage_free_gib', 'phase2_authorized'):
            self.assertIn(field, issues)


if __name__ == '__main__':
    unittest.main()
