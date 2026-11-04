"""Pinned Trivy installation and fail-closed scanning (Python standard library)."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tarfile
import time
import urllib.request

# Update version and digest together from the upstream release checksums.
TRIVY_VERSION = "0.76.1"
TRIVY_SHA256 = "c7cbe3137fb8a48a17574bede3dd6beb16742d1e9772929940fc90082c39d9c0"


def install(directory):
    url = (f"https://github.com/aquasecurity/trivy/releases/download/v{TRIVY_VERSION}/"
           f"trivy_{TRIVY_VERSION}_Linux-64bit.tar.gz")
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=30) as response:
                content = response.read()
            break
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)
    if hashlib.sha256(content).hexdigest() != TRIVY_SHA256:
        raise ValueError("Trivy release checksum mismatch")
    directory.mkdir(parents=True, exist_ok=True)
    # Extract only the named binary; never trust paths in a downloaded archive.
    with tarfile.open(fileobj=io.BytesIO(content), mode="r:gz") as archive:
        member = archive.getmember("trivy")
        if not member.isfile():
            raise ValueError("Trivy archive has no regular binary")
        (directory / "trivy").write_bytes(archive.extractfile(member).read())
    (directory / "trivy").chmod(0o755)
    print(f"Installed Trivy {TRIVY_VERSION}; SHA256 verified: {TRIVY_SHA256}")


def scan(kind, target, directory):
    directory.mkdir(parents=True, exist_ok=True)
    report = directory / "trivy.json"
    table = directory / "trivy.txt"
    # A stale report must never stand in for a failed or empty new scan.
    report.unlink(missing_ok=True)
    table.unlink(missing_ok=True)
    status = {"state": "error", "target": target, "kind": kind}
    exit_code = 2
    try:
        # Prevent ambient TRIVY_* settings from silently changing the policy.
        environment = {k: v for k, v in os.environ.items() if not k.startswith("TRIVY_")}
        with (directory / "scan.log").open("w", encoding="utf-8") as log:
            def run(arguments):
                subprocess.run(["trivy", *arguments], check=True, env=environment,
                               stdout=log, stderr=subprocess.STDOUT)
            run(["--version"])
            run([kind, *(["--scanners", "vuln"] if kind == "image" else []),
                 "--config", "", "--ignorefile", "", "--ignore-unfixed=false",
                 "--severity", "UNKNOWN,LOW,MEDIUM,HIGH,CRITICAL", "--exit-code", "0",
                 "--format", "json", "--output", str(report), "--timeout", "10m",
                 "--no-progress", target])
            data = json.loads(report.read_text(encoding="utf-8"))
            results = data.get("Results")
            if data.get("SchemaVersion") != 2 or not isinstance(results, list):
                raise ValueError("Missing or invalid Trivy results")
            if not any(result.get("Packages") for result in results):
                raise ValueError("Trivy scanned no packages")
            run(["convert", "--config", "", "--format", "table", "--output", str(table),
                 str(report)])
            findings = [v for result in results for v in result.get("Vulnerabilities", [])]
            blocking = [v for v in findings if v["Severity"] in {"HIGH", "CRITICAL"}]
            # No exceptions are active. All raw findings remain in both reports.
            exit_code = 1 if blocking else 0
            status.update(state="blocked" if blocking else "passed",
                          findings=len(findings), blocking=len(blocking))
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError) as error:
        status["error"] = str(error)
    finally:
        (directory / "status.json").write_text(json.dumps(status, indent=2) + "\n", encoding="utf-8")
        log_path = directory / "scan.log"
        if log_path.exists():
            print(log_path.read_text(encoding="utf-8", errors="replace"))
        if table.exists():
            print(table.read_text(encoding="utf-8", errors="replace"))
        print(json.dumps(status))
    return exit_code


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    subcommands = parser.add_subparsers(dest="command", required=True)
    installer = subcommands.add_parser("install")
    installer.add_argument("directory", type=Path)
    scanner = subcommands.add_parser("scan")
    scanner.add_argument("kind", choices=["sbom", "image"])
    scanner.add_argument("target")
    scanner.add_argument("directory", type=Path)
    args = parser.parse_args()
    if args.command == "install":
        install(args.directory)
    else:
        raise SystemExit(scan(args.kind, args.target, args.directory))
