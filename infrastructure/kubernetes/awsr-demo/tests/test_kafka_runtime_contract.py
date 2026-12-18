import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MESSAGING = ROOT / "stateful" / "messaging-and-objects.yaml"
SCHEDULING = ROOT / "apps" / "scheduling-subscription-delivery.yaml"
STORAGE = ROOT / "stateful" / "storage-class.yaml"
BACKUP_POLICY = ROOT / "stateful" / "backup-policy.yaml"


class KafkaRuntimeContractTest(unittest.TestCase):
    def test_scoped_provisioner_has_correct_secret_provenance_and_never_rotates_existing_principals(self):
        manifest = MESSAGING.read_text(encoding="utf-8")
        self.assertIn(
            'tutornet.io/required-provisioning-keys: "kafka-provisioning:{admin-user,admin-password,SCHEDULING_PASSWORD,SOCIAL_GRAPH_PASSWORD};kafka-runtime:{truststore-password}"',
            manifest,
        )
        self.assertIn("kafka-scoped-principal-provisioner", manifest)
        self.assertIn("provision-new-principals.sh", manifest)
        self.assertIn("if ! existing_config=\"$(kafka-configs.sh --bootstrap-server \"${bootstrap}\" --command-config \"${client_properties}\" --describe --entity-type users --entity-name \"${username}\")\"; then", manifest)
        self.assertIn("refusing to create or alter credentials", manifest)
        self.assertIn("if grep -q 'SCRAM-SHA-' <<<\"${existing_config}\"; then", manifest)
        self.assertIn(': "${KAFKA_ADMIN_PASSWORD:?missing Kafka admin password}"', manifest)
        self.assertIn("name: KAFKA_ADMIN_USER, valueFrom: {secretKeyRef: {name: kafka-provisioning, key: admin-user, optional: false}}", manifest)
        self.assertIn("name: KAFKA_ADMIN_PASSWORD, valueFrom: {secretKeyRef: {name: kafka-provisioning, key: admin-password, optional: false}}", manifest)
        self.assertIn("--describe --entity-type users --entity-name \"${username}\"", manifest)
        self.assertIn(
            "for entry in scheduling-service:SCHEDULING_PASSWORD social-graph-service:SOCIAL_GRAPH_PASSWORD; do",
            manifest,
        )
        scoped_job = re.search(
            r"(?ms)^apiVersion: batch/v1\nkind: Job\nmetadata:\n  name: kafka-scoped-principal-provisioner\n(.*?)(?=^---$)",
            manifest,
        )
        self.assertIsNotNone(scoped_job)
        self.assertNotIn("envFrom:", scoped_job.group(1))
        self.assertIn(
            "--allow-principal User:scheduling-service --operation WRITE --topic scheduling.events.v1",
            manifest,
        )
        self.assertIn(
            "--allow-principal User:social-graph-service --operation WRITE --topic social-graph.events.v1",
            manifest,
        )

    def test_provisioner_is_limited_to_scheduling_and_social_graph_publish_access(self):
        manifest = MESSAGING.read_text(encoding="utf-8")
        script_match = re.search(r"(?ms)^  provision\.sh: \|\n(.*?)(?=^---$)", manifest)
        self.assertIsNotNone(script_match)
        script = script_match.group(1)

        self.assertIn("scheduling-service:SCHEDULING_PASSWORD", script)
        self.assertIn("social-graph-service:SOCIAL_GRAPH_PASSWORD", script)
        self.assertRegex(script, r"topics=.*\bscheduling\.events\.v1\b")
        self.assertIn(
            "--allow-principal User:scheduling-service --operation WRITE --topic scheduling.events.v1",
            script,
        )
        self.assertIn(
            "--allow-principal User:social-graph-service --operation WRITE --topic social-graph.events.v1",
            script,
        )
        self.assertIn("scheduling.events.v1", script)
        self.assertIn(
            'tutornet.io/required-provisioning-keys: "kafka-provisioning:{admin-user,admin-password,IDENTITY_PASSWORD,PROFILE_PASSWORD,SKILL_PASSWORD,MARKETPLACE_PASSWORD,SOCIAL_CONTENT_PASSWORD,FEED_PASSWORD,NOTIFICATION_PASSWORD,SEARCH_PASSWORD,REVIEW_PASSWORD,SCHEDULING_PASSWORD,SOCIAL_GRAPH_PASSWORD};kafka-runtime:{truststore-password}"',
            manifest,
        )
        for principal in ("scheduling-service", "social-graph-service"):
            self.assertNotRegex(script, rf"User:{principal}[^\n]*--operation READ")
            self.assertNotRegex(script, rf"User:{principal}[^\n]*--group")

    def test_scheduling_secret_contract_fails_closed_on_missing_runtime_keys(self):
        manifest = SCHEDULING.read_text(encoding="utf-8")
        required_keys = (
            "DB_PASSWORD",
            "JWT_ISSUER_URI",
            "RELATIONSHIP_VERIFIER_URL",
            "RELATIONSHIP_VERIFIER_TOKEN",
            "SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG",
            "SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_PASSWORD",
        )
        for key in required_keys:
            self.assertRegex(
                manifest,
                rf"name: {key}, valueFrom: \{{secretKeyRef: \{{name: scheduling-service-runtime, key: {key}, optional: false\}}\}}",
            )
        self.assertIn(
            "JAAS principal User:scheduling-service password must match kafka-provisioning:SCHEDULING_PASSWORD",
            manifest,
        )
        self.assertIn(
            "JAAS principal User:social-graph-service password must match kafka-provisioning:SOCIAL_GRAPH_PASSWORD",
            (ROOT / "apps" / "social-graph-delivery.yaml").read_text(encoding="utf-8"),
        )

    def test_elasticsearch_storage_is_nondefault_retained_and_backup_gated(self):
        storage = STORAGE.read_text(encoding="utf-8")
        self.assertRegex(storage, r"(?s)name: elasticsearch-local-retain.*?provisioner: rancher\.io/local-path")
        self.assertRegex(storage, r"(?s)name: elasticsearch-local-retain.*?reclaimPolicy: Retain")
        self.assertRegex(storage, r"(?s)name: elasticsearch-local-retain.*?storageclass\.kubernetes\.io/is-default-class: \"false\"")
        backup_policy = BACKUP_POLICY.read_text(encoding="utf-8")
        self.assertIn("elasticsearch: execution-disabled-until-approved-image-volume-node-and-recovery-target", backup_policy)
        self.assertIn("Retain protects against PVC deletion, not worker loss", backup_policy)
        self.assertIn("isolated version-compatible restore before Search indexing is enabled", backup_policy)


if __name__ == "__main__":
    unittest.main()
