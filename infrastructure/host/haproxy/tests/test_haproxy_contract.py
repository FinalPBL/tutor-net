"""Offline stdlib checks for the VM1 HAProxy contract baseline."""

from pathlib import Path
import re
import unittest


TESTS_DIR = Path(__file__).resolve().parent
HAPROXY_DIR = TESTS_DIR.parent
CONFIG_PATH = HAPROXY_DIR / "haproxy.cfg"
ANSIBLE_DIR = HAPROXY_DIR / "ansible"
ROLE_TASKS = ANSIBLE_DIR / "roles" / "haproxy" / "tasks" / "main.yml"
ROLE_DEFAULTS = ANSIBLE_DIR / "roles" / "haproxy" / "defaults" / "main.yml"
SITE = ANSIBLE_DIR / "site.yml"
ANSIBLE_README = ANSIBLE_DIR / "README.md"
FIREWALL_POLICY = HAPROXY_DIR.parent / "network" / "firewall-policy.example.yml"
FIREWALL_MATRIX = HAPROXY_DIR.parent / "network" / "FIREWALL-MATRIX.md"
REQUIRED_ENDPOINT_VARIABLES = (
    "haproxy_traefik_http_host",
    "haproxy_traefik_http_port",
    "haproxy_traefik_https_host",
    "haproxy_traefik_https_port",
)


# These patterns are deliberately high-confidence indicators rather than a
# generic word scan: documentation may discuss secrets without containing one.
OBVIOUS_SECRET_PATTERNS = (
    re.compile(r"-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----"),
    re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
    re.compile(r"\b(?:ghp|github_pat|glpat|xox[baprs])-[A-Za-z0-9-]{20,}\b"),
    re.compile(r"\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\b"),
    re.compile(
        r"(?i)\b(?:authorization|proxy-authorization)\s*:\s*bearer\s+"
        r"[A-Za-z0-9._~-]{20,}"
    ),
    re.compile(
        r"(?i)\b(?:password|passwd|secret|token|api[_-]?key)\s*[:=]\s*"
        r"['\"][^'\"\n]{8,}['\"]"
    ),
)


# A positive live claim is prohibited, while explicit uncertainty or
# conditional statements remain allowed for honest phase-boundary documentation.
LIVE_TERM_PATTERN = re.compile(
    r"\b(?:live|runtime|production)\b.*\b"
    r"(?:verified|confirmed|tested|observed|reachable|healthy|working|successful|"
    r"passed|responding|responded|available)\b",
    re.IGNORECASE,
)
LIVE_UNCERTAINTY_PATTERN = re.compile(
    r"\b(?:only\s+after|only\s+if|until|pending|unknown|not_run|not\s+live|"
    r"no\s+live|when|if|unverified|unconfirmed)\b",
    re.IGNORECASE,
)
LIVE_NEGATED_CLAIM_PATTERN = re.compile(
    r"\bnot\s+(?:verified|confirmed|tested|observed|reachable|healthy|working|"
    r"successful|passed|responding|responded|available)\b",
    re.IGNORECASE,
)


def _live_claim_segments(line):
    return re.split(r"[.;!?]+", line)



def _normalize_markdown_line(line):
    """Remove Markdown block prefixes before evaluating a document line."""
    return re.sub(
        r"^\s*(?:(?:[-*+]\s+)|(?:>\s*)|(?:#{1,6}\s+))+",
        "",
        line,
    ).strip()


def _is_positive_live_claim(line):
    normalized = _normalize_markdown_line(line)
    return any(
        LIVE_TERM_PATTERN.search(segment)
        and not LIVE_UNCERTAINTY_PATTERN.search(segment)
        and not LIVE_NEGATED_CLAIM_PATTERN.search(segment)
        for segment in _live_claim_segments(normalized)
    )


def _nearby_markdown():
    """Return parent and test-directory Markdown documents in stable order."""
    return sorted(HAPROXY_DIR.glob("*.md")) + sorted(TESTS_DIR.glob("*.md"))


def _read_documents():
    return "\n\n".join(
        path.read_text(encoding="utf-8") for path in _nearby_markdown()
    )


class HAProxyContractTests(unittest.TestCase):
    """Verify only repository-visible baseline facts; no network access is used."""

    @classmethod
    def setUpClass(cls):
        cls.config = CONFIG_PATH.read_text(encoding="utf-8")
        cls.documents = _read_documents()

    def test_config_uses_tcp_mode(self):
        self.assertRegex(self.config, r"(?im)^\s*mode\s+tcp\b")

    def test_ansible_disables_fact_gathering(self):
        site = SITE.read_text(encoding="utf-8")
        self.assertRegex(site, r"(?m)^\s*gather_facts:\s*false\s*$")

    def test_role_validates_rendered_config_and_keeps_backup(self):
        tasks = ROLE_TASKS.read_text(encoding="utf-8")
        self.assertRegex(tasks, r"(?m)^\s*backup:\s*true\s*$")
        self.assertIn('validate: "haproxy -c -f %s"', tasks)

    def test_ansible_readme_describes_rendering_and_check_mode_boundary(self):
        readme = ANSIBLE_README.read_text(encoding="utf-8")
        self.assertIn(
            "The parent `infrastructure/host/haproxy/haproxy.cfg` file is an "
            "unrendered\nJinja template.",
            readme,
        )
        self.assertIn("Never pass that source file directly to `haproxy -c`", readme)
        self.assertIn("`--check --diff` is a **target-connected dry run**", readme)

    def test_ansible_never_uses_the_unrendered_config_command(self):
        for path in (SITE, ROLE_TASKS, ROLE_DEFAULTS, ANSIBLE_README):
            self.assertNotIn(
                "haproxy -c -f haproxy.cfg",
                path.read_text(encoding="utf-8"),
                msg=f"invalid source-template validation command in {path}",
            )

    def test_defaults_leave_endpoint_variables_unconfigured(self):
        defaults = ROLE_DEFAULTS.read_text(encoding="utf-8")
        for variable in REQUIRED_ENDPOINT_VARIABLES:
            self.assertRegex(defaults, rf"(?m)^\s*{variable}:\s*null\s*$")
        for legacy_value in ("192.168.1.10", "30080", "30443"):
            self.assertNotIn(legacy_value, defaults)

    def test_frontends_bind_to_templated_http_and_https_ports(self):
        self.assertIn(
            "bind {{ haproxy_bind_address }}:{{ haproxy_http_bind_port }}",
            self.config,
        )
        self.assertIn(
            "bind {{ haproxy_bind_address }}:{{ haproxy_https_bind_port }}",
            self.config,
        )

    def test_required_template_variables_and_logging_exist(self):
        for placeholder in (
            "{{ haproxy_traefik_http_host }}",
            "{{ haproxy_traefik_http_port }}",
            "{{ haproxy_traefik_https_host }}",
            "{{ haproxy_traefik_https_port }}",
        ):
            self.assertIn(placeholder, self.config)

        self.assertRegex(self.config, r"(?im)^\s*option\s+tcplog\b")
        self.assertRegex(self.config, r"(?im)^\s*log\s+global\b")
        self.assertRegex(self.config, r"(?im)^\s*hard-stop-after\s+\S+")

    def test_backend_servers_use_tcp_checks(self):
        self.assertRegex(self.config, r"(?im)^\s*server\b[^\n]*\bcheck\b")

    def test_connect_client_and_server_timeouts_exist(self):
        for timeout_name in ("connect", "client", "server"):
            self.assertRegex(
                self.config,
                rf"(?im)^\s*timeout\s+{timeout_name}\s+\S+",
                msg=f"missing timeout {timeout_name}",
            )

    def test_tunnel_checks_exist_and_legacy_endpoints_are_absent(self):
        self.assertRegex(self.config, r"(?im)^\s*timeout\s+tunnel\s+\S+")
        self.assertRegex(self.config, r"(?im)^\s*option\s+tcp-check\b")
        config_without_jinja = re.sub(
            r"\{\{.*?\}\}|\{%.*?%\}", "", self.config, flags=re.DOTALL
        )
        for legacy_value in ("192.168.1.10", "30080", "30443"):
            self.assertNotIn(legacy_value, config_without_jinja)

    def test_baseline_does_not_terminate_tls_or_send_proxy(self):
        config_without_comments = re.sub(r"(?m)#.*$", "", self.config)
        self.assertNotRegex(config_without_comments, r"(?i)\bssl\b")
        self.assertNotRegex(
            config_without_comments,
            r"(?i)\b(?:crt|crt-list|ca-file|ca-base|verify|"
            r"ssl_certificate|certificate)\b",
        )
        self.assertNotRegex(config_without_comments, r"(?i)\bsend-proxy(?:-v[12])?\b")

    def test_documents_record_phase_boundary(self):
        self.assertIn("PHASE1_BLOCKED", self.documents)
        self.assertIn("NOT_AUTHORIZED", self.documents)
        for line in self.documents.splitlines():
            self.assertFalse(
                _is_positive_live_claim(line),
                msg=f"unexpected live claim: {line}",
            )

    def test_firewall_policy_is_explicitly_non_deployable(self):
        policy = FIREWALL_POLICY.read_text(encoding="utf-8")
        matrix = FIREWALL_MATRIX.read_text(encoding="utf-8")
        self.assertIn("status: PHASE1_BLOCKED", policy)
        self.assertIn("activation: NOT_AUTHORIZED", policy)
        self.assertIn("OWNER_SUPPLIED_", policy)
        self.assertIn("Proposed, Not Applied", matrix)
        self.assertIn("not proof of live enforcement", matrix)

    def test_legacy_single_vm_values_are_not_deployable_defaults(self):
        for path in (CONFIG_PATH, ROLE_DEFAULTS, FIREWALL_POLICY):
            content = path.read_text(encoding="utf-8")
            for legacy_value in ("192.168.1.10", "30080", "30443"):
                self.assertNotIn(legacy_value, content, msg=f"legacy value in {path}")

    def test_live_claim_detection_is_condition_aware(self):
        conditional_line = (
            "- **Description:** thresholds confirmed correct only after "
            "VM2 live behavior is verified."
        )
        self.assertFalse(_is_positive_live_claim(conditional_line))
        self.assertTrue(_is_positive_live_claim("Live behavior was verified successfully"))
        self.assertFalse(
            _is_positive_live_claim("Live endpoint is reachable when approval is present")
        )
        self.assertFalse(_is_positive_live_claim("Live endpoint was not reachable"))
        self.assertTrue(
            _is_positive_live_claim(
                "Live endpoint is reachable; certificate status is unknown"
            )
        )
        self.assertTrue(_is_positive_live_claim("Live endpoint responded successfully"))

    def test_test_files_contain_no_obvious_secrets(self):
        for path in sorted(TESTS_DIR.rglob("*")):
            if not path.is_file() or path.suffix == ".pyc":
                continue
            content = path.read_text(encoding="utf-8")
            for pattern in OBVIOUS_SECRET_PATTERNS:
                self.assertIsNone(
                    pattern.search(content),
                    msg=f"possible secret pattern in {path.name}: {pattern.pattern}",
                )


if __name__ == "__main__":
    unittest.main()
