import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
POLICIES = ROOT / "policies.yaml"
SUBSCRIPTION = ROOT / "apps" / "scheduling-subscription-delivery.yaml"


class SubscriptionJwksContractTest(unittest.TestCase):
    def test_subscription_uses_identity_issuer_and_declares_only_own_runtime_secret_key(self):
        manifest = SUBSCRIPTION.read_text(encoding="utf-8")
        config = re.search(
            r"(?ms)^kind: ConfigMap\nmetadata:\n  name: subscription-service-config\n(.*?)(?=^---$)",
            manifest,
        )
        self.assertIsNotNone(config)
        self.assertIn("tutornet.io/required-runtime-keys: DB_PASSWORD", config.group(1))
        self.assertNotIn("required-runtime-keys: DB_PASSWORD,JWT_ISSUER_URI", config.group(1))
        self.assertIn(
            "valueFrom: {secretKeyRef: {name: identity-service-runtime, key: JWT_ISSUER_URI}}",
            manifest,
        )

    def test_canonical_jwks_policy_adds_subscription_without_widening_destination(self):
        manifest = POLICIES.read_text(encoding="utf-8")
        policy = re.search(
            r"(?ms)^kind: NetworkPolicy\nmetadata:\n  name: tutornet-staging-awsr-jwks-canonical-egress\n(.*?)(?=^---$|\Z)",
            manifest,
        )
        self.assertIsNotNone(policy)
        rule = policy.group(1)
        for peer in (
            "skill-service",
            "marketplace-service",
            "review-service",
            "notification-service",
            "feed-service",
            "subscription-service",
        ):
            self.assertIn(peer, rule)
        self.assertIn("cidr: 13.237.32.207/32", rule)
        self.assertIn("port: 443", rule)
        self.assertNotIn("0.0.0.0/0", rule)
        self.assertNotIn("port: 80", rule)


if __name__ == "__main__":
    unittest.main()
