"""Static Phase 1 safety checks; no Ansible, host, or network access is required."""
from __future__ import annotations

import re
import unittest
from pathlib import Path

VM3_ROOT = Path(__file__).resolve().parents[1]
REPO_ROOT = VM3_ROOT.parents[2]
CONFIG_FILES = [
    VM3_ROOT / "ansible.cfg",
    VM3_ROOT / "inventories" / "vm3.yml.example",
    VM3_ROOT / "group_vars" / "vm3.yml.example",
    VM3_ROOT / "playbooks" / "preflight.yml",
    VM3_ROOT / "playbooks" / "validate.yml",
    VM3_ROOT / "roles" / "vm3_validate" / "defaults" / "main.yml",
    VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml",
    *sorted((VM3_ROOT / "templates").rglob("*.j2")),
]
KAFKA_PROPERTIES = VM3_ROOT / "templates" / "kafka" / "server.properties.j2"


def without_comments(source: str) -> str:
    return "\n".join(
        line for line in source.splitlines() if not line.lstrip().startswith(("#", ";"))
    )


SENTINEL_KAFKA_VALUES = {
    "vm3_kafka_process_roles": "broker,controller",
    "vm3_kafka_node_id": "7",
    "vm3_kafka_controller_quorum_voters": "7@CONTROLLER_HOST:CONTROLLER_PORT",
    "vm3_kafka_metadata_log_dir": "KAFKA_METADATA_DIR",
    "vm3_kafka_log_dirs": ("KAFKA_LOG_DIR", "KAFKA_LOG_DIR_2"),
    "vm3_kafka_listeners": "CONTROLLER://:CONTROLLER_PORT,INTERNAL://:INTERNAL_PORT,CLIENT://:CLIENT_PORT",
    "vm3_kafka_advertised_listeners": "CLIENT://CLIENT_HOST:CLIENT_PORT",
    "vm3_kafka_listener_security_protocol_map": "CONTROLLER:PLAINTEXT,INTERNAL:PLAINTEXT,CLIENT:PLAINTEXT",
    "vm3_kafka_inter_broker_listener_name": "INTERNAL",
    "vm3_kafka_controller_listener_names": "CONTROLLER",
    "vm3_kafka_offsets_topic_replication_factor": "ONE",
    "vm3_kafka_transaction_state_log_replication_factor": "ONE",
    "vm3_kafka_transaction_state_log_min_isr": "ONE",
}
JINJA_EXPRESSION = re.compile(r"{{\s*(?P<expression>[^{}]+?)\s*}}")


def render_kafka_sentinel(source: str) -> str:
    def replace(match) -> str:
        expression = match.group("expression").strip()
        if expression == "vm3_kafka_log_dirs | join(',')":
            return ",".join(SENTINEL_KAFKA_VALUES["vm3_kafka_log_dirs"])
        name = expression.split("|", 1)[0].strip()
        if name not in SENTINEL_KAFKA_VALUES:
            raise AssertionError(f"unsupported Jinja expression in sentinel: {expression}")
        return str(SENTINEL_KAFKA_VALUES[name])

    return JINJA_EXPRESSION.sub(replace, source)


KUBERNETES_OWNERSHIP_KINDS = frozenset({
    "deployment",
    "daemonset",
    "job",
    "cronjob",
    "service",
    "configmap",
    "secret",
    "statefulset",
    "persistentvolume",
    "persistentvolumeclaim",
    "application",
    "applicationset",
})
KUBERNETES_VM3_MARKERS = re.compile(
    r"(?i)\b(?:vm3|postgres(?:ql)?|pgbouncer|redis|kafka|zookeeper|minio|backup)\b"
)


def kubernetes_documents(source: str) -> tuple[str, ...]:
    return tuple(document for document in re.split(r"(?m)^---\s*$", source) if document.strip())


def kubernetes_kind(document: str) -> str | None:
    match = re.search(r"(?m)^\ufeff?kind:\s*([A-Za-z][A-Za-z0-9]*)\s*$", document)
    return match.group(1).lower() if match else None


def is_argocd_control_plane_redis(path: Path, document: str) -> bool:
    if kubernetes_kind(document) not in KUBERNETES_OWNERSHIP_KINDS:
        return False
    metadata = re.search(r"(?m)^\ufeff?metadata:[ \t]*\n(?P<body>(?:[ \t]+[^\n]*(?:\n|$))*)", document)
    metadata_text = metadata.group("body").lower() if metadata else ""
    namespace = re.search(r"(?m)^\s+namespace:\s*([^\s#]+)", metadata_text)
    name = re.search(r"(?m)^\s+name:\s*([^\s#]+)", metadata_text)
    if not namespace or namespace.group(1) != "argocd" or not name:
        return False
    resource_name = name.group(1)
    return "redis" in resource_name and (
        "argocd" in resource_name or "argocd" in {part.lower() for part in path.parts}
    )


class Vm3PolicyTest(unittest.TestCase):
    def test_example_keeps_all_apply_authorizations_disabled(self) -> None:
        variables = (VM3_ROOT / "group_vars" / "vm3.yml.example").read_text(encoding="utf-8")
        self.assertRegex(variables, r"(?m)^vm3_apply_enabled:\s*false\s*$")
        self.assertRegex(variables, r"(?m)^vm3_apply_authorized:\s*false\s*$")
        self.assertRegex(variables, r"(?m)^vm3_live_inventory_authorized:\s*false\s*$")

    def test_kafka_properties_contract_is_explicit(self) -> None:
        variables = (VM3_ROOT / "group_vars" / "vm3.yml.example").read_text(encoding="utf-8")
        properties = KAFKA_PROPERTIES.read_text(encoding="utf-8")
        required_variables = (
            "vm3_kafka_process_roles",
            "vm3_kafka_node_id",
            "vm3_kafka_controller_quorum_voters",
            "vm3_kafka_metadata_log_dir",
            "vm3_kafka_log_dirs",
            "vm3_kafka_listeners",
            "vm3_kafka_advertised_listeners",
            "vm3_kafka_listener_security_protocol_map",
            "vm3_kafka_inter_broker_listener_name",
            "vm3_kafka_controller_listener_names",
            "vm3_kafka_offsets_topic_replication_factor",
            "vm3_kafka_transaction_state_log_replication_factor",
            "vm3_kafka_transaction_state_log_min_isr",
        )
        for name in required_variables:
            self.assertIn(name, variables)
            self.assertIn(name, properties)
        self.assertIn("metadata.log.dir=", properties)
        self.assertIn("log.dirs=", properties)
        self.assertIn("vm3_kafka_server_properties_path", variables)
        self.assertNotRegex(without_comments(properties), r"(?i)zookeeper|https?://|\b(?:\d{1,3}\.){3}\d{1,3}\b")

    def test_kafka_sentinel_rendering_separates_listener_roles(self) -> None:
        rendered = render_kafka_sentinel(KAFKA_PROPERTIES.read_text(encoding="utf-8"))
        self.assertIn("listeners=CONTROLLER://:CONTROLLER_PORT,INTERNAL://:INTERNAL_PORT,CLIENT://:CLIENT_PORT", rendered)
        self.assertIn("advertised.listeners=CLIENT://CLIENT_HOST:CLIENT_PORT", rendered)
        self.assertNotIn("advertised.listeners=CONTROLLER://", rendered)
        self.assertIn("controller.listener.names=CONTROLLER", rendered)
        self.assertNotIn("controller.listener.names=CONTROLLER://", rendered)
        self.assertIn("process.roles=broker,controller", rendered)
        self.assertIn("controller.quorum.voters=7@CONTROLLER_HOST:CONTROLLER_PORT", rendered)
        self.assertIn("metadata.log.dir=KAFKA_METADATA_DIR", rendered)
        self.assertIn("log.dirs=KAFKA_LOG_DIR,KAFKA_LOG_DIR_2", rendered)
        self.assertIn("offsets.topic.replication.factor=ONE", rendered)
        self.assertIn("transaction.state.log.replication.factor=ONE", rendered)
        self.assertIn("transaction.state.log.min.isr=ONE", rendered)
        self.assertNotRegex(rendered, r"(?i)https?://|-----BEGIN|\b(?:\d{1,3}\.){3}\d{1,3}\b")
        self.assertNotIn("cluster.id", rendered.lower())

    def test_kafka_internal_topic_values_are_null_until_apply_gate(self) -> None:
        variables = (VM3_ROOT / "group_vars" / "vm3.yml.example").read_text(encoding="utf-8")
        defaults = (VM3_ROOT / "roles" / "vm3_validate" / "defaults" / "main.yml").read_text(encoding="utf-8")
        for name in (
            "vm3_kafka_offsets_topic_replication_factor",
            "vm3_kafka_transaction_state_log_replication_factor",
            "vm3_kafka_transaction_state_log_min_isr",
        ):
            self.assertRegex(variables, rf"(?m)^{name}:\s*null\s*$")
            self.assertRegex(defaults, rf"(?m)^{name}:\s*null\s*$")
        role = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        self.assertRegex(role, r"(?s)vm3_kafka_offsets_topic_replication_factor.*?when: vm3_apply_enabled")

    def test_kafka_listener_names_are_not_endpoints(self) -> None:
        variables = (VM3_ROOT / "group_vars" / "vm3.yml.example").read_text(encoding="utf-8")
        role = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        self.assertIn("vm3_kafka_inter_broker_listener_name | default('', true) is not search('://|:')", role)
        self.assertIn("vm3_kafka_controller_listener_names | default('', true) is not search('://|:')", role)
        self.assertRegex(variables, r"(?m)^vm3_kafka_inter_broker_listener_name:\s*null\s*$")
        self.assertRegex(variables, r"(?m)^vm3_kafka_controller_listener_names:\s*null\s*$")

    def test_kafka_paths_are_separate_and_not_temporary(self) -> None:
        variables = (VM3_ROOT / "group_vars" / "vm3.yml.example").read_text(encoding="utf-8")
        role = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        active = without_comments(variables + role)
        for name in (
            "vm3_kafka_metadata_mount",
            "vm3_kafka_logs_mount",
            "vm3_kafka_metadata_mount_persistent",
            "vm3_kafka_logs_mount_persistent",
            "vm3_kafka_metadata_log_dir",
            "vm3_kafka_log_dirs",
            "vm3_kafka_server_properties_path",
        ):
            self.assertIn(name, active)
        self.assertNotRegex(active, r"(?i)(^|[=: ])(/tmp|/var/lib/docker|/var/lib/containers|overlay)(/|$)")

    def test_validation_retains_separate_authorization_inputs(self) -> None:
        role = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        self.assertIn("vm3_apply_authorized", role)
        self.assertIn("vm3_live_inventory_authorized", role)
        self.assertIn("vm3_apply_enabled", role)
        self.assertIn("default('', true)", role)
        self.assertIn("default([], true)", role)
        self.assertIn("vm3_owner", role)

    def test_vm3_config_has_no_zookeeper_or_mutating_validation_module(self) -> None:
        text = "\n".join(without_comments(path.read_text(encoding="utf-8")) for path in CONFIG_FILES)
        self.assertNotIn("zookeeper", text.lower())
        forbidden_modules = r"(?m)^\s*(?:ansible\.(?:builtin|posix)\.|community\.general\.)?(?:apt|package|dnf|yum|file|template|copy|service|systemd|user|group|mount|filesystem|command|shell|uri|postgresql|kafka_topics|aws_s3):"
        tasks = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        self.assertIsNone(re.search(forbidden_modules, tasks))

    def test_no_literal_secret_or_endpoint_material(self) -> None:
        text = "\n".join(without_comments(path.read_text(encoding="utf-8")) for path in CONFIG_FILES)
        self.assertNotRegex(text, r"-----BEGIN [A-Z ]+-----")
        self.assertNotRegex(text, r"(?i)https?://")
        self.assertNotRegex(text, r"(?m)^\s*(?:password|secret|token|access_key|secret_key):\s*['\"]?(?!null\s*$)[^#\n\[\]{},]+['\"]?\s*$")
        self.assertNotRegex(text, r"\b(?:\d{1,3}\.){3}\d{1,3}\b")

    def test_kubernetes_tree_does_not_gain_vm3_ownership(self) -> None:
        k8s_root = REPO_ROOT / "infrastructure" / "kubernetes"
        for path in (*k8s_root.rglob("*.yaml"), *k8s_root.rglob("*.yml")):
            content = path.read_text(encoding="utf-8")
            for document in kubernetes_documents(content):
                if kubernetes_kind(document) not in KUBERNETES_OWNERSHIP_KINDS:
                    continue
                if is_argocd_control_plane_redis(path, document):
                    continue
                # Ownership comes from resource identity and workload images, not
                # dashboard prose, alerts or external dependency references.
                identity = re.search(r"(?m)^metadata:[ \t]*\n(?:[ \t]+[^\n]*(?:\n|$))*", document)
                images = "\n".join(re.findall(r"(?m)^\s+image:\s*(.+)$", document))
                ownership = (identity.group() if identity else "") + images
                self.assertIsNone(KUBERNETES_VM3_MARKERS.search(ownership), path.as_posix())

    def test_validate_role_is_assertion_only(self) -> None:
        tasks = (VM3_ROOT / "roles" / "vm3_validate" / "tasks" / "main.yml").read_text(encoding="utf-8")
        modules = re.findall(r"(?m)^\s+ansible\.builtin\.([a-z_]+):", tasks)
        self.assertTrue(modules)
        self.assertTrue(all(module == "assert" for module in modules), modules)


if __name__ == "__main__":
    unittest.main()
