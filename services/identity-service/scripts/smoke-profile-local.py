#!/usr/bin/env python3
"""Real Identity JWT + access-context acceptance test. Provision is a Kafka fixture.

Requires both local services and the existing smoke admin. Never prints credentials.
"""
import base64
import json
from pathlib import Path
import re
import secrets
import shlex
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
PROFILE = ROOT.parent / "profile-service"
CHECKS = []


def call(port, method, path, body=None, token=None, expected=200, label=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(f"http://127.0.0.1:{port}" + path, method=method,
        headers=headers, data=None if body is None else json.dumps(body).encode())
    try:
        response = urllib.request.urlopen(req, timeout=15)
    except urllib.error.HTTPError as error:
        response = error
    raw = response.read()
    assert response.status == expected, f"{label or path}: expected {expected}, got {response.status}"
    CHECKS.append({"label": label or path, "port": port, "method": method, "status": response.status})
    return json.loads(raw) if raw else None


def encode(value):
    return base64.urlsafe_b64encode(value).decode().rstrip("=")


def signed_variant(token, changes=None, header_changes=None):
    header, claims, _ = token.split(".")
    header = json.loads(base64.urlsafe_b64decode(header + "=="))
    claims = json.loads(base64.urlsafe_b64decode(claims + "=="))
    header.update(header_changes or {})
    claims.update(changes or {})
    content = encode(json.dumps(header).encode()) + "." + encode(json.dumps(claims).encode())
    sig = subprocess.run(["openssl", "dgst", "-sha256", "-sign", str(ROOT / ".local/keys/private.pem")],
        input=content.encode(), capture_output=True, check=True).stdout
    return content + "." + encode(sig)


call(8081, "GET", "/actuator/health", label="Identity health")
call(8083, "GET", "/actuator/health", label="Profile health")
admin = json.loads((ROOT / ".local/smoke-credentials.json").read_text())["admin"]
at = call(8081, "POST", "/api/v1/auth/login", {"email": admin["email"], "password": admin["password"]})["accessToken"]
email, password = "integration-" + secrets.token_hex(5) + "@local.test", secrets.token_urlsafe(24)
uid = call(8081, "POST", "/api/v1/auth/register", {"email": email, "password": password}, expected=201)["userId"]
verification = None
for _ in range(20):
    messages = json.load(urllib.request.urlopen("http://127.0.0.1:58025/api/v1/messages"))["messages"]
    found = next((m for m in messages if any(t["Address"] == email for t in m["To"])), None)
    if found:
        detail = json.load(urllib.request.urlopen("http://127.0.0.1:58025/api/v1/message/" + found["ID"]))
        verification = re.search(r"#token=([A-Za-z0-9_-]{43})", detail["Text"])[1]
        break
    time.sleep(.25)
assert verification, "Verification message not received"
call(8081, "POST", "/api/v1/auth/email-verifications/confirm", {"token": verification}, expected=204)
tokens = call(8081, "POST", "/api/v1/auth/login", {"email": email, "password": password})
token = tokens["accessToken"]
header = json.loads(base64.urlsafe_b64decode(token.split(".")[0] + "=="))
assert header["alg"] == "RS256" and header["typ"] == "at+jwt"
path = "/api/v1/profiles/me"
call(8083, "GET", path, token=token, expected=404, label="Real JWT and context accepted; profile not yet provisioned")
event = {"eventId": str(uuid.uuid4()), "eventType": "identity.user.provisioned", "eventVersion": 1,
    "producer": "local-acceptance-fixture", "occurredAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
    "payload": {"userId": uid, "fullName": "Local integration fixture"}}
subprocess.run(["docker", "compose", "-f", "compose.yaml", "-f", "compose.identity-local.yaml", "exec", "-T", "kafka",
    "/opt/kafka/bin/kafka-console-producer.sh", "--bootstrap-server", "kafka:19092", "--topic", "identity.user-events.v1",
    "--property", "parse.key=true", "--property", "key.separator=|"], cwd=PROFILE,
    input=uid + "|" + json.dumps(event) + "\n", text=True, check=True, stdout=subprocess.DEVNULL)
for _ in range(40):
    try:
        mine = call(8083, "GET", path, token=token, label="Real JWT + real access-context + provision fixture")
        break
    except AssertionError as error:
        if "got 404" not in str(error):
            raise
        time.sleep(.25)
else:
    raise AssertionError("Fixture provision not consumed")
assert mine["userId"] == uid
call(8083, "GET", path, expected=401, label="Missing JWT rejected")
for changes, hdr, label in [({"aud": ["wrong-service"]}, {}, "Wrong audience"),
        ({"iss": "https://wrong.invalid"}, {}, "Wrong issuer"),
        ({"exp": int(time.time()) - 120}, {}, "Expired JWT"),
        ({}, {"typ": "id+jwt"}, "Wrong JWT type")]:
    call(8083, "GET", path, token=signed_variant(token, changes, hdr), expected=401, label=label)
parts = token.split(".")
parts[2] = ("A" if parts[2][0] != "A" else "B") + parts[2][1:]
call(8083, "GET", path, token=".".join(parts), expected=401, label="Wrong signature")
base = "/api/v1/admin/users/" + uid
reason = {"reason": "Local Identity Profile acceptance test"}
call(8081, "POST", base + "/lock", reason, token=at, expected=204)
call(8083, "GET", path, token=token, expected=403, label="Locked account rejected through real access-context")
call(8081, "POST", base + "/unlock", reason, token=at, expected=204)
call(8083, "GET", path, token=token, label="Unlock visible through real access-context; Profile does not check sid")
call(8081, "GET", "/api/v1/users/me", token=token, expected=401, label="Old JWT remains revoked at Identity")
tokens = call(8081, "POST", "/api/v1/auth/login", {"email": email, "password": password})
token = tokens["accessToken"]
call(8081, "POST", "/api/v1/auth/logout", {"refreshToken": tokens["refreshToken"]}, expected=204)
call(8081, "GET", "/api/v1/users/me", token=token, expected=401, label="Logout takes effect at Identity")
call(8083, "GET", path, token=token, label="Confirmed limitation: Profile accepts logged-out JWT until expiry")
(ROOT / ".local/profile-integration-report.json").write_text(json.dumps({"timestamp": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
    "provisionSource": "Explicit Kafka test fixture, not Identity producer", "checks": CHECKS}, indent=2))
print(f"PASS: {len(CHECKS)} real-service checks; provision is an explicit fixture; delayed Profile session revocation confirmed")
