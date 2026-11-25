"""Parse and render the actual contract; never contact a host or install units.

Requires PyYAML and Jinja2 (also supplied by an Ansible controller).
"""
from pathlib import Path
import re
import unittest

import yaml
from jinja2 import Environment, StrictUndefined, meta

ROOT = Path(__file__).resolve().parents[1]


class Vm3ContractTest(unittest.TestCase):
    def test_phase1_gate_cannot_be_turned_into_apply(self):
        tasks = yaml.safe_load((ROOT / "roles/vm3_validate/tasks/main.yml").read_text())
        expressions = tasks[0]["ansible.builtin.assert"]["that"]
        env = Environment(undefined=StrictUndefined)
        env.filters["bool"] = bool
        for enabled, allowed in ((False, True), (True, False), ("false", False)):
            values = dict(vm3_apply_enabled=enabled, vm3_apply_authorized=True,
                          vm3_live_inventory_authorized=True, vm3_owner="ansible-systemd")
            with self.subTest(enabled=enabled):
                accepted = all(env.compile_expression(expr)(**values) for expr in expressions)
                self.assertEqual(accepted, allowed)

    def test_preflight_does_not_collect_environment_or_execute_local_facts(self):
        play = yaml.safe_load((ROOT / "playbooks/preflight.yml").read_text())[0]
        self.assertFalse(play["gather_facts"])
        task = next(t for t in play["tasks"] if "ansible.builtin.setup" in t)
        setup = task["ansible.builtin.setup"] or {}
        subsets = setup.get("gather_subset", [])
        self.assertIn("!all", subsets)
        self.assertIn("!min", subsets)
        self.assertNotIn("local", subsets)
        self.assertNotIn("env", subsets)
        self.assertTrue(task.get("no_log"))

    def test_every_template_input_is_declared_and_strictly_renderable(self):
        values = yaml.safe_load((ROOT / "group_vars/vm3.yml.example").read_text())
        env = Environment(undefined=StrictUndefined)
        # Disposable render fixture values; no VM address, credential or runtime claim.
        fixture = {name: (f"/fixture/{name}" if value is None else value)
                   for name, value in values.items()}
        for name in ("vm3_postgresql_service_user", "vm3_pgbouncer_service_user",
                     "vm3_kafka_service_user", "vm3_redis_service_user",
                     "vm3_minio_service_user", "vm3_backup_service_user"):
            fixture[name] = "fixture"
        for path in sorted((ROOT / "templates").rglob("*.j2")):
            source = path.read_text()
            inputs = meta.find_undeclared_variables(env.parse(source))
            with self.subTest(template=path.name):
                self.assertFalse(inputs - values.keys(), f"Undeclared: {inputs - values.keys()}")
                rendered = env.from_string(source).render(fixture)
                self.assertNotRegex(rendered, r"{{|\b(?:None|UNKNOWN)\b")

    def test_playbooks_and_role_only_use_reviewed_non_mutating_modules(self):
        for path in [*sorted((ROOT / "playbooks").glob("*.yml")),
                     ROOT / "roles/vm3_validate/tasks/main.yml"]:
            content = yaml.safe_load(path.read_text())
            tasks = content[0].get("tasks", []) if "playbooks" in path.parts else content
            self.assertTrue(tasks or content[0].get("roles"))
            for task in tasks:
                keys = set(task) - {"name", "when", "no_log", "changed_when", "failed_when", "tags"}
                allowed = {"ansible.builtin.assert", "ansible.builtin.debug"}
                if path.name == "preflight.yml":
                    allowed.add("ansible.builtin.setup")
                self.assertEqual(len(keys), 1, task["name"])
                self.assertTrue(keys <= allowed, (path, keys))

    def test_yaml_has_no_duplicate_keys(self):
        class UniqueLoader(yaml.SafeLoader):
            pass

        def mapping(loader, node):
            pairs = loader.construct_pairs(node)
            result = {}
            for key, value in pairs:
                if key in result:
                    raise AssertionError(f"Duplicate YAML key: {key}")
                result[key] = value
            return result

        UniqueLoader.add_constructor(yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG, mapping)
        paths = [p for p in ROOT.rglob("*") if p.is_file() and re.search(r"\.ya?ml(?:\.example)?$", p.name)]
        self.assertTrue(paths)
        for path in paths:
            with self.subTest(path=path.relative_to(ROOT)):
                self.assertIsNotNone(yaml.load(path.read_text(), Loader=UniqueLoader))


if __name__ == "__main__":
    unittest.main()
