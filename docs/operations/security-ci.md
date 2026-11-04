# Repository security CI

Only root `.github/workflows/*.yml` workflows execute in GitHub Actions.
Service-local workflow copies are not repository checks. Security runs on every
pull request, pushes to `dev` and `main`, manual dispatches, and the weekly
schedule (scheduled workflows use the default branch).

## Dependency and image policy

`Dependency Vulnerability Scan` resolves the Profile service's own Maven project
with pinned CycloneDX Maven plugin 2.9.3. The production SBOM includes direct and
transitive compile, runtime, provided and system dependencies; test scope is
explicitly excluded. Provided/system scopes are included conservatively, even
when supplied outside the application archive. Optional platform capabilities
being disabled at runtime does not remove their packaged dependencies from this
scan. No POM, business code, or capability flag is changed by security CI.

A second, all-scope SBOM includes test dependencies. `scopes.json` records both
the production package URLs and the set present only in the test-inclusive
graph. A package shared by production and tests remains a production dependency.
Test-only packages are inventory evidence, not part of the production gate.

All vulnerability severities, including vulnerabilities without a fix, remain
in `trivy.json` and `trivy.txt`. Any HIGH or CRITICAL finding blocks the job.
LOW, MEDIUM and UNKNOWN findings remain visible. Scanner configuration files,
ignore files and ambient `TRIVY_*` environment settings cannot silently override
this policy. Image scans use the same policy, including OS and library packages.

The shared runner returns:

| Exit | Meaning |
|---|---|
| 0 | Successful scan, package inventory present, no HIGH/CRITICAL findings |
| 1 | Successful scan with blocking vulnerabilities |
| 2 | Scanner launch, database, execution, malformed/empty report or conversion failure |

Trivy's raw scan uses exit code zero **for findings only** so that all-severity
reports can be completed before the Python gate evaluates HIGH/CRITICAL.
Any nonzero scanner process result is an error, including exit code 1;
download and database failures cannot become successful scans. Empty package
inventories also fail. `status.json` distinguishes blocked findings from scanner
errors; it does not claim findings are absent when the scanner failed.

Artifact steps use `always()`. Dependency artifacts contain the production and
all-scope SBOMs, scope inventory, generation/install/scan logs, raw JSON, table
and gate status when those stages completed. Image artifacts contain install
and scan evidence. A failed download or incomplete scan may have only logs,
not a vulnerability report; no clean report is fabricated. Image publishing
still requires a successful scan.

## Exception policy

There are **no active vulnerability exceptions** and no blanket ignore mechanism.
A developer cannot accept risk by adding `.trivyignore`, `--ignore-unfixed`,
`continue-on-error`, an environment variable or a severity filter.

Any proposed exception requires a dedicated reviewed policy change approved by
the repository's security owner/maintainer before it can affect a gate. The
approval must identify the advisory, exact package and affected version, exact
service/image, production exposure, justification, compensating controls,
responsible owner, tracking issue and expiry date. An approval must be linked
to the change; expired or unmatched exceptions must fail closed. Findings must
remain visible in raw reports and any accepted findings must be listed in gate
evidence. This remediation grants no exceptions. Until a scoped, validated
exception implementation is reviewed, all HIGH/CRITICAL findings block.

## Reproducible Trivy installation

`scripts/security_ci.py install <directory>` downloads Trivy 0.76.1's Linux x64
release directly from GitHub over HTTPS. The version and SHA256 digest are
pinned together in source, verified before extraction, and shared by SBOM,
service-image and MinIO-image jobs. Only the named regular `trivy` file is
extracted. Downloads have a 30-second timeout and at most three attempts;
checksum errors fail immediately. No sudo, apt repository, mutable install
script, or `get.trivy.dev` resolver is used.

For upgrades, review the upstream release and independently verify the archive
digest against its [release checksums](https://github.com/aquasecurity/trivy/releases/tag/v0.76.1).
Update the version and digest together, then run the offline checks and a real
scan. The vulnerability database remains live and is updated by Trivy; failure
to obtain a usable database fails the scan, rather than skipping the check.

## CodeQL coverage

The Java/Kotlin job uses manual build mode with Java 21. It explicitly runs
`clean compile` for both the golden template and `services/profile-service`
after CodeQL initialization. The template is built for analysis, never deployed.
After analysis, the source archive must contain every production Java class
source from both components. Documentation-only `package-info.java` metadata
files are excluded because CodeQL does not archive them. Missing or empty
class coverage fails the job. The artifact
contains SARIF and `coverage.txt`, with separate extracted source counts.

The job requests `security-events: write` and attempts SARIF publication to
GitHub code scanning. An entitlement or permission rejection remains a failing
check; upload is not disabled to make the job green. Extraction verification
still runs after a successful build even if analysis/publication fails, and
SARIF is retained as an Actions artifact when generated. Successful extraction,
successful local analysis and successful publication are separate outcomes.
For private repositories, an administrator must enable GitHub Code Security
(Advanced Security entitlement) and allow the workflow's security-events write
permission before publication can succeed. Other services and frontend Kotlin
are not claimed as covered by this job.

## Verification and incident evidence

Run offline simulations from the repository root:

```powershell
python -m unittest discover -s scripts -p test_security_ci.py -v
```

The checks simulate clean, LOW/MEDIUM, HIGH/CRITICAL without fixed versions,
scanner errors (including exit code 1), malformed and empty reports, download
failure, checksum mismatch and safe archive extraction. They never modify
production dependencies. The same checks run in the dependency job.

For a real Linux scan after generating the production SBOM:

```bash
python3 scripts/security_ci.py install "$RUNNER_TEMP/trivy-bin"
export PATH="$RUNNER_TEMP/trivy-bin:$PATH"
python3 scripts/security_ci.py scan sbom \
  services/profile-service/target/security-bom/bom.json reports/dependency
```

Profile PR #40's [Security run 41808544340](https://github.com/FinalPBL/tutor-net/actions/runs/41808544340)
successfully scanned its Profile SBOM, but the command omitted a failing findings
exit code, hid unfixed findings, and retained no report. Its CodeQL autobuild
compiled `spring-backend-microservice-template` only. The earlier
[CI run 41800736850](https://github.com/FinalPBL/tutor-net/actions/runs/41800736850)
failed in the Trivy action's installer with curl exit code 6 before scanning;
the reported incident was resolution of `get.trivy.dev`. The subsequent
[CI run 41808544363](https://github.com/FinalPBL/tutor-net/actions/runs/41808544363)
completed a real image scan. Installation reliability, vulnerability enforcement
and CodeQL scope are separate concerns; a green prior run proves neither the
new gate nor Profile source coverage.
