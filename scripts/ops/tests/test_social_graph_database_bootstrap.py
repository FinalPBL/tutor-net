"""Regression coverage for Social Graph PostgreSQL provisioning safety."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

import yaml


ROOT = Path(__file__).resolve().parents[3]
MANIFEST = ROOT / "infrastructure/kubernetes/awsr-demo/stateful/data-services.yaml"
BOOTSTRAP = ROOT / "scripts/ops/bootstrap-service-databases.sh"


def bash_executable():
    if os.name != "nt":
        return shutil.which("bash")

    git = shutil.which("git")
    if git:
        candidate = Path(git).resolve().parents[1] / "bin" / "bash.exe"
        if candidate.is_file():
            return str(candidate)
    return None


class SocialGraphDatabaseBootstrapTest(unittest.TestCase):
    def setUp(self):
        self.documents = [doc for doc in yaml.safe_load_all(MANIFEST.read_text(encoding="utf-8")) if doc]

    def test_fresh_postgres_init_uses_the_social_graph_runtime_credential(self):
        config = next(doc for doc in self.documents if doc.get("kind") == "ConfigMap" and doc["metadata"]["name"] == "postgres-init")
        init_script = config["data"]["00-create-service-databases.sh"]
        self.assertIn("social_graph_db:social_graph_user", init_script)

        postgres = next(doc for doc in self.documents if doc.get("kind") == "StatefulSet" and doc["metadata"]["name"] == "postgres")
        pod = postgres["spec"]["template"]["spec"]
        postgres_container = next(container for container in pod["containers"] if container["name"] == "postgres")
        postgres_env = {entry["name"]: entry for entry in postgres_container["env"]}
        self.assertEqual(
            postgres_env["SOCIAL_GRAPH_USER_PASSWORD"]["valueFrom"]["secretKeyRef"],
            {"name": "pgbouncer-runtime", "key": "SOCIAL_GRAPH_PASSWORD"},
        )

        pgbouncer = next(doc for doc in self.documents if doc.get("kind") == "Deployment" and doc["metadata"]["name"] == "pgbouncer")
        pgbouncer_pod = pgbouncer["spec"]["template"]["spec"]
        pgbouncer_init = next(container for container in pgbouncer_pod["initContainers"] if container["name"] == "pgbouncer-userlist")
        pgbouncer_env = {entry["name"]: entry for entry in pgbouncer_init["env"]}
        self.assertEqual(
            pgbouncer_env["SOCIAL_GRAPH_PASSWORD"]["valueFrom"]["secretKeyRef"],
            {"name": "pgbouncer-runtime", "key": "SOCIAL_GRAPH_PASSWORD"},
        )

    def test_persistent_postgres_claim_is_retained(self):
        postgres = next(doc for doc in self.documents if doc.get("kind") == "StatefulSet" and doc["metadata"]["name"] == "postgres")
        self.assertEqual(postgres["spec"]["replicas"], 0)
        claim = postgres["spec"]["volumeClaimTemplates"][0]
        self.assertEqual(claim["metadata"]["annotations"]["argocd.argoproj.io/sync-options"], "Prune=false")
        self.assertEqual(claim["spec"]["storageClassName"], "gp3")
        self.assertEqual(claim["spec"]["resources"]["requests"]["storage"], "20Gi")

    @unittest.skipUnless(bash_executable(), "Bash is required to exercise the protected provisioning helper")
    def test_helper_creates_missing_social_graph_database_and_role(self):
        result, calls = self.run_helper("fresh")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("CREATE ROLE", calls)
        self.assertIn("CREATE DATABASE", calls)
        self.assertNotIn("ALTER ROLE", calls)
        self.assertNotIn("DROP DATABASE", calls)

    @unittest.skipUnless(bash_executable(), "Bash is required to exercise the protected provisioning helper")
    def test_helper_verifies_existing_database_without_mutating_it(self):
        result, calls = self.run_helper("existing")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("OK: verified/created requested service databases and roles", result.stdout)
        self.assertIn("pg_get_userbyid", calls)
        self.assertNotIn("CREATE ROLE", calls)
        self.assertNotIn("CREATE DATABASE", calls)
        self.assertNotIn("ALTER ROLE", calls)
        self.assertNotIn("DROP DATABASE", calls)

    @unittest.skipUnless(bash_executable(), "Bash is required to exercise the protected provisioning helper")
    def test_helper_refuses_existing_database_with_wrong_owner(self):
        result, calls = self.run_helper("wrong-owner")
        self.assertEqual(result.returncode, 2)
        self.assertIn("refusing ownership or data changes", result.stderr)
        self.assertNotIn("CREATE ROLE", calls)
        self.assertNotIn("CREATE DATABASE", calls)
        self.assertNotIn("ALTER ROLE", calls)
        self.assertNotIn("DROP DATABASE", calls)

    def run_helper(self, scenario):
        bash = bash_executable()
        with tempfile.TemporaryDirectory(prefix="social-graph-bootstrap-test-") as tmp:
            tmp_path = Path(tmp)
            psql = tmp_path / "psql"
            log = tmp_path / "psql.log"
            psql.write_text(
                "#!/usr/bin/env bash\n"
                "set -eu\n"
                "printf 'CALL %s\\n' \"$*\" >> \"$PSQL_CALL_LOG\"\n"
                "case \"$*\" in\n"
                "  *'SELECT 1 FROM pg_roles'*) if [[ \"$PSQL_TEST_MODE\" != fresh ]]; then printf '1\\n'; fi ;;\n"
                "  *'SELECT 1 FROM pg_database'*) if [[ \"$PSQL_TEST_MODE\" != fresh ]]; then printf '1\\n'; fi ;;\n"
                "  *'SELECT pg_get_userbyid'*) if [[ \"$PSQL_TEST_MODE\" == wrong-owner ]]; then printf 'unexpected_owner\\n'; else printf 'social_graph_user\\n'; fi ;;\n"
                "  *) printf 'SQL\\n' >> \"$PSQL_CALL_LOG\"; cat >> \"$PSQL_CALL_LOG\" ;;\n"
                "esac\n",
                encoding="utf-8",
            )
            psql.chmod(0o755)

            env = os.environ.copy()
            env.update(
                {
                    "BOOTSTRAP_SERVICES": "social-graph",
                    "POSTGRES_HOST": "127.0.0.1",
                    "POSTGRES_USER": "postgres_admin",
                    "POSTGRES_PASSWORD": "synthetic-admin-password",
                    "SOCIAL_GRAPH_DB_NAME": "social_graph_db",
                    "SOCIAL_GRAPH_DB_USER": "social_graph_user",
                    "SOCIAL_GRAPH_USER_PASSWORD": "synthetic-service-password",
                    "SOCIAL_GRAPH_RUNTIME_SECRET_KEY": "social-graph-service-runtime:DB_PASSWORD",
                    "PSQL_TEST_MODE": scenario,
                    "PSQL_CALL_LOG": str(log),
                    "PATH": str(tmp_path) + os.pathsep + env.get("PATH", ""),
                }
            )
            result = subprocess.run(
                [bash, str(BOOTSTRAP)],
                cwd=ROOT,
                env=env,
                capture_output=True,
                text=True,
                encoding="utf-8",
                timeout=15,
            )
            calls = log.read_text(encoding="utf-8") if log.exists() else ""
            return result, calls


if __name__ == "__main__":
    unittest.main()
