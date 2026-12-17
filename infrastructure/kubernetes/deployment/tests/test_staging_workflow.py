from pathlib import Path
import shlex
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[4]
WORKFLOW = ROOT / ".github" / "workflows" / "staging-deploy.yml"
DEPLOY_SCRIPT = ROOT / "infrastructure" / "kubernetes" / "deployment" / "deploy-staging.sh"
SOURCE_GATE = ROOT / ".github" / "workflows" / "staging-deploy-source.yml"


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
        for service in ("scheduling-service", "subscription-service", "social-graph-service"):
            self.assertIn(service, self.source)
        self.assertIn("case \"${STAGING_SERVICE:-}\"", self.source)
        self.assertIn("tutornet-staging", self.source)
        self.assertIn("from guarded_rollout import deploy", self.source)
        self.assertIn('"$NAMESPACE" "$DEPLOYMENT" "$CONTAINER" "$IMAGE_REF"', self.source)
        self.assertIn("target deployment must have at least one desired replica", self.source)
        for permission in ("auth can-i get", "auth can-i patch"):
            self.assertIn(permission, self.source)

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
            "STAGING_APPROVED_SCHEDULING_DIGEST",
            "STAGING_APPROVED_SUBSCRIPTION_DIGEST",
            "STAGING_APPROVED_SOCIAL_GRAPH_DIGEST",
        ):
            self.assertIn(setting, self.source)
        for repository in (
            "tutornet/aws-demo/scheduling",
            "tutornet/aws-demo/subscription",
            "tutornet/aws-demo/social-graph",
        ):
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
        values = {"GITHUB_REF": "refs/heads/dev", "STAGING_SERVICE": "identity-service; touch bad"}
        result = self.run_preflight(values)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("outside the fixed staging allowlist", result.stderr)

    def test_digest_mismatch_stops_before_external_commands(self):
        digest = "sha256:" + "a" * 64
        values = {
            "GITHUB_REF": "refs/heads/dev",
            "STAGING_DEPLOYMENT_ENABLED": "enable-staging-deploy",
            "STAGING_AWS_ROLE_ARN": "arn:aws:iam::316658061951:role/staging-deploy",
            "STAGING_AWS_REGION": "ap-southeast-2",
            "STAGING_AWS_ACCOUNT_ID": "316658061951",
            "STAGING_SSM_TARGET": "i-0123456789abcdef0",
            "STAGING_KUBECONFIG_B64": "YQ==",
            "STAGING_SERVICE": "scheduling-service",
            "STAGING_IMAGE_DIGEST": digest,
            "STAGING_APPROVED_SCHEDULING_DIGEST": "sha256:" + "b" * 64,
        }
        result = self.run_preflight(values)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("does not match", result.stderr)

    @staticmethod
    def run_preflight(values):
        assignments = " ".join(f"{key}={shlex.quote(value)}" for key, value in values.items())
        result = subprocess.run(
            [
                "bash",
                "-c",
                f"env {assignments} bash infrastructure/kubernetes/deployment/deploy-staging.sh preflight",
            ],
            cwd=ROOT,
            capture_output=True,
            text=True,
            check=False,
        )
        return result


if __name__ == "__main__":
    unittest.main()
