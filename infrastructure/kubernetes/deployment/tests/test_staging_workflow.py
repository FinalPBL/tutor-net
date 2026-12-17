from pathlib import Path
import os
import re
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[4]
WORKFLOW = ROOT / ".github" / "workflows" / "staging-deploy.yml"
DEPLOY_SCRIPT = ROOT / "infrastructure" / "kubernetes" / "deployment" / "deploy-staging.sh"
SOURCE_GATE = ROOT / ".github" / "workflows" / "staging-deploy-source.yml"
DIGEST = "sha256:" + "a" * 64
TARGETS = (
    ("tutornet-staging", "scheduling-service", "scheduling-service", "scheduling", "SCHEDULING"),
    ("tutornet-staging", "subscription-service", "subscription-service", "subscription", "SUBSCRIPTION"),
    ("tutornet-staging", "social-graph-service", "social-graph-service", "social-graph", "SOCIAL_GRAPH"),
    ("tutornet-staging", "identity-service", "identity-service", "identity", "IDENTITY"),
    ("tutornet-staging", "feed-service", "feed-service", "feed", "FEED"),
    ("tutornet-staging", "social-content-service", "social-content-service", "social-content", "SOCIAL_CONTENT"),
    ("tutornet-staging", "profile-service", "profile-service", "profile", "PROFILE"),
    ("tutornet-staging", "skill-service", "skill-service", "skill", "SKILL"),
    ("tutornet-gateway", "api-gateway", "gateway", "api-gateway", "API_GATEWAY"),
    ("tutornet-gateway", "web", "web", "web", "WEB"),
)
VALID_PREFLIGHT = {
    "GITHUB_REF": "refs/heads/dev",
    "STAGING_DEPLOYMENT_ENABLED": "enable-staging-deploy",
    "STAGING_AWS_ROLE_ARN": "arn:aws:iam::316658061951:role/staging-deploy",
    "STAGING_AWS_REGION": "ap-southeast-2",
    "STAGING_AWS_ACCOUNT_ID": "316658061951",
    "STAGING_SSM_TARGET": "i-0123456789abcdef0",
    "STAGING_KUBECONFIG_B64": "YQ==",
    "STAGING_IMAGE_DIGEST": DIGEST,
}


class StagingDeploymentWorkflowTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        workflow = WORKFLOW.read_text(encoding="utf-8") if WORKFLOW.exists() else ""
        deploy_script = DEPLOY_SCRIPT.read_text(encoding="utf-8") if DEPLOY_SCRIPT.exists() else ""
        cls.workflow = workflow
        helper = DEPLOY_SCRIPT.with_name("guarded_rollout.py").read_text(encoding="utf-8")
        cls.source = "\n".join((workflow, deploy_script, helper))

    def test_dispatch_is_manual_and_environment_protected(self):
        self.assertIn("workflow_dispatch:", self.workflow)
        self.assertNotIn("pull_request:", self.workflow)
        self.assertIn("environment: staging-deploy", self.workflow)
        self.assertIn("id-token: write", self.workflow)
        self.assertIn("role-duration-seconds: 1800", self.workflow)
        job_env = self.workflow.split("    env:", 1)[1].split("    steps:", 1)[0]
        self.assertNotIn("secrets.STAGING_KUBECONFIG_B64", job_env)
        self.assertNotIn("secrets.STAGING_DEPLOYMENT_ENABLED", job_env)

    def test_deployment_is_restricted_to_dev_and_fixed_service_map(self):
        self.assertIn("refs/heads/dev", self.source)
        for service in (row[1] for row in TARGETS):
            self.assertIn(service, self.source)
        self.assertIn("case \"${STAGING_SERVICE:-}\"", self.source)
        self.assertIn("tutornet-staging", self.source)
        self.assertIn("from guarded_rollout import deploy", self.source)
        self.assertIn('"$NAMESPACE" "$DEPLOYMENT" "$CONTAINER" "$IMAGE_REF"', self.source)
        self.assertIn("target deployment must have at least one desired replica", self.source)
        for permission in ("auth can-i get", "auth can-i patch"):
            self.assertIn(permission, self.source)
        readme = (ROOT / "infrastructure" / "kubernetes" / "deployment" / "README.md").read_text()
        self.assertIn("13-service plus", readme)
        self.assertIn("tuples above are eligible for this workflow", readme)
        self.assertIn("exact `resourceNames`", readme)
        self.assertIn("api-gateway` plus `web` in", readme)

    def test_digest_approval_precedes_oidc_and_ecr_pull_precedes_ssm(self):
        preflight = self.workflow.index("deploy-staging.sh preflight")
        oidc = self.workflow.index("Configure temporary AWS credentials with OIDC")
        pull = self.workflow.index("Verify approved ECR image is available by digest")
        deploy = self.workflow.index("Deploy over the private SSM tunnel and verify rollout")
        self.assertLess(preflight, oidc)
        self.assertLess(oidc, pull)
        self.assertLess(pull, deploy)
        self.assertIn("aws ecr get-login-password", self.workflow)
        self.assertIn('grep -Fx "Digest: $STAGING_IMAGE_DIGEST"', self.workflow)

    def test_offline_source_tests_run_on_related_pull_requests(self):
        source_gate = SOURCE_GATE.read_text(encoding="utf-8")
        self.assertIn("infrastructure/kubernetes/deployment/**", source_gate)
        self.assertIn(".github/workflows/staging-deploy.yml", source_gate)
        self.assertIn("unittest discover -s infrastructure/kubernetes/deployment/tests", source_gate)

    def test_settings_and_approved_digest_fail_closed(self):
        for setting in (
            "STAGING_AWS_ROLE_ARN",
            "STAGING_AWS_REGION",
            "STAGING_AWS_ACCOUNT_ID",
            "STAGING_SSM_TARGET",
            "STAGING_KUBECONFIG_B64",
            *(f"STAGING_APPROVED_{row[4]}_DIGEST" for row in TARGETS),
        ):
            self.assertIn(setting, self.source)
        for repository in (f"tutornet/aws-demo/{row[3]}" for row in TARGETS):
            self.assertIn(repository, self.source)
        self.assertIn("316658061951.dkr.ecr.ap-southeast-2.amazonaws.com", self.source)
        self.assertIn("sha256:[0-9a-f]{64}", self.source)
        self.assertIn("docker pull", self.source)
        readme = (
            ROOT / "infrastructure" / "kubernetes" / "deployment" / "README.md"
        ).read_text(encoding="utf-8")
        for permission in (
            "ecr:GetAuthorizationToken",
            "ecr:BatchCheckLayerAvailability",
            "ecr:BatchGetImage",
            "ecr:GetDownloadUrlForLayer",
        ):
            self.assertIn(permission, readme)

    def test_kubernetes_api_is_accessed_only_over_ssm_loopback_tunnel(self):
        self.assertIn("AWS-StartPortForwardingSession", self.source)
        self.assertIn("--document-name AWS-StartPortForwardingSession", self.source)
        self.assertIn("127.0.0.1:16443", self.source)
        self.assertIn("STAGING_KUBECONFIG_B64", self.source)
        self.assertIn("kubectl config view --minify", self.source)

    def test_tunnel_opened_on_final_poll_is_accepted(self):
        self.assertIn("tunnel_open=0", self.source)
        self.assertIn("tunnel_open=1", self.source)
        self.assertIn("(( tunnel_open == 1 ))", self.source)

    def test_rollout_and_rollback_are_bounded_and_recorded(self):
        self.assertIn("ROLLOUT_SECONDS = 180", self.source)
        self.assertNotIn("rollout undo", self.source)
        self.assertNotIn("set image", self.source)
        self.assertIn("rollback_status", self.source)
        self.assertIn("actions/upload-artifact", self.source)
        self.assertIn("if: always()", self.source)

    def test_scope_has_no_broad_or_infrastructure_mutations(self):
        for forbidden in (
            "kubectl apply",
            "kubectl delete",
            "kubectl scale",
            "terraform apply",
            "aws ssm send-command",
        ):
            self.assertNotIn(forbidden, self.source)

    def test_unknown_service_stops_before_external_commands(self):
        for target in ("identity-service; touch bad", "marketplace-service", "tutornet-gateway/web"):
            with self.subTest(target=target):
                result = self.run_preflight({"STAGING_SERVICE": target})
                self.assertNotEqual(result.returncode, 0)
                self.assertIn("outside the fixed staging allowlist", result.stderr)

    def test_only_explicit_tuples_are_selectable_and_resolve_in_preflight(self):
        choices = re.findall(r"^          - ([a-z-]+)$", self.workflow, re.MULTILINE)
        self.assertCountEqual(choices, [row[1] for row in TARGETS])
        for namespace, deployment, container, repo, env_key in TARGETS:
            with self.subTest(deployment=deployment):
                setting = f"STAGING_APPROVED_{env_key}_DIGEST"
                self.assertIn(f"{setting}: ${{{{ vars.{setting} }}}}", self.workflow)
                result = self.run_preflight(
                    {**VALID_PREFLIGHT, "STAGING_SERVICE": deployment, setting: DIGEST}
                )
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(result.stdout.splitlines(), [
                    f"{namespace}/{deployment}/{container}",
                    f"image_ref=316658061951.dkr.ecr.ap-southeast-2.amazonaws.com/tutornet/aws-demo/{repo}@{DIGEST}",
                ])

    def test_gateway_requires_its_own_approved_digest(self):
        result = self.run_preflight({
            **VALID_PREFLIGHT, "STAGING_SERVICE": "api-gateway",
            "STAGING_APPROVED_API_GATEWAY_DIGEST": "", "STAGING_APPROVED_WEB_DIGEST": DIGEST,
        })
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("selected service has no valid approved digest", result.stderr)

    def test_kubectl_uses_verified_release_pin(self):
        self.assertIn("kubectl_version='v1.35.10'", self.workflow)
        self.assertIn("c49a28f1f4efc4d475ed05f47f2ce8e563bf7bef69ed77fe1b924ea6d83b6327", self.workflow)
        self.assertIn("sha256sum --check --status", self.workflow)

    def test_digest_mismatch_stops_before_external_commands(self):
        values = {
            **VALID_PREFLIGHT,
            "STAGING_SERVICE": "scheduling-service",
            "STAGING_APPROVED_SCHEDULING_DIGEST": "sha256:" + "b" * 64,
        }
        result = self.run_preflight(values)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("does not match", result.stderr)

    @staticmethod
    def run_preflight(values):
        assignments = [f"{key}={value}" for key, value in values.items()]
        # Stubs only satisfy presence checks and the loopback kubeconfig read.
        command = """
            set -e
            export RUNNER_TEMP="$(mktemp -d)"
            trap 'rm -rf -- "$RUNNER_TEMP"' EXIT
            export GITHUB_OUTPUT="$RUNNER_TEMP/output"
            kubectl() {
                [[ "$1 $2 $3" == "config view --minify" ]] || return 1
                printf 'https://127.0.0.1:16443'
            }
            aws() { return 1; }
            docker() { return 1; }
            function session-manager-plugin { return 1; }
            source infrastructure/kubernetes/deployment/deploy-staging.sh preflight
            printf "%s/%s/%s\n" "$NAMESPACE" "$DEPLOYMENT" "$CONTAINER"
            cat "$GITHUB_OUTPUT"
        """
        command_line = (
            ["wsl.exe", "--exec", "/usr/bin/env", *assignments, "/bin/bash", "-c", command]
            if os.name == "nt"
            else ["env", *assignments, "bash", "-c", command]
        )
        result = subprocess.run(
            command_line,
            cwd=ROOT,
            capture_output=True,
            text=True,
            check=False,
        )
        return result


if __name__ == "__main__":
    unittest.main()
