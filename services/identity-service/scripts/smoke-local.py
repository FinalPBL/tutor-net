#!/usr/bin/env python3
"""Exercise the 24 selected operations against the dedicated local stack.

Creates disposable users and bootstraps the first admin only on an empty admin
catalog. Credentials remain in .local/smoke-credentials.json (0600).
"""
import base64
import json
import os
from pathlib import Path
import re
import secrets
import shlex
import subprocess
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
os.chdir(ROOT)
ENV = dict(line.split("=", 1) for line in (ROOT / ".local/runtime.env").read_text().splitlines() if line and not line.startswith("#"))
ENV = {k: shlex.split(v)[0] for k, v in ENV.items()}
RESULTS = []


def call(method, path, body=None, bearer=None, expected=200, basic=None, api=None):
    headers = {"Content-Type": "application/json"}
    if bearer:
        headers["Authorization"] = "Bearer " + bearer
    if basic:
        headers["Authorization"] = "Basic " + base64.b64encode(basic.encode()).decode()
    request = urllib.request.Request("http://127.0.0.1:8081" + path,
        data=json.dumps(body).encode() if body is not None else None,
        headers=headers, method=method)
    try:
        response = urllib.request.urlopen(request, timeout=15)
    except urllib.error.HTTPError as error:
        response = error
    raw = response.read()
    assert response.status == expected, f"{method} {path}: expected {expected}, got {response.status}"
    RESULTS.append({"api": api, "method": method, "path": path, "status": response.status})
    return json.loads(raw) if raw else None


def mail_token(email, subject):
    for _ in range(120):
        messages = json.load(urllib.request.urlopen("http://127.0.0.1:58025/api/v1/messages"))["messages"]
        for message in messages:
            if subject in message["Subject"] and any(t["Address"] == email for t in message["To"]):
                detail = json.load(urllib.request.urlopen("http://127.0.0.1:58025/api/v1/message/" + message["ID"]))
                return re.search(r"#token=([A-Za-z0-9_-]{43})", detail["Text"])[1]
        time.sleep(.25)
    raise AssertionError("Local SMTP message not received")


def register(email, password):
    call("POST", "/api/v1/auth/register", {"email": email}, expected=202, api="02")
    call("POST", "/api/v1/auth/email-verifications/resend", {"email": email}, expected=202, api="04")
    user = call("POST", "/api/v1/auth/registrations/complete", {"token": mail_token(email, "finish registration"), "password": password}, expected=200, api="03")
    return user["userId"]


def login(email, password):
    return call("POST", "/api/v1/auth/login", {"email": email, "password": password}, api="05")


call("GET", "/actuator/health", api="01")
credentials_path = ROOT / ".local/smoke-credentials.json"
if credentials_path.exists():
    admin = json.loads(credentials_path.read_text())["admin"]
else:
    admin = {"email": "admin-" + secrets.token_hex(5) + "@local.test", "password": secrets.token_urlsafe(24)}
    admin["userId"] = register(admin["email"], admin["password"])
    command = ["docker", "compose", "--env-file", ".local/runtime.env", "-f", "compose.local.yaml", "exec", "-T", "postgres", "psql", "-U", "identity_local", "-d", "identity_local", "-v", "user_id=" + admin["userId"]]
    subprocess.run(command, input=(ROOT / "scripts/bootstrap-admin.sql").read_text(), text=True, check=True, stdout=subprocess.DEVNULL)
    credentials_path.touch(mode=0o600)
    credentials_path.write_text(json.dumps({"admin": admin}, indent=2))
at = login(admin["email"], admin["password"])["accessToken"]
email, password = "learner-" + secrets.token_hex(5) + "@local.test", secrets.token_urlsafe(24)
uid = register(email, password)
tokens = login(email, password)
ut = tokens["accessToken"]
call("GET", "/api/v1/users/me", bearer=ut, api="11")
tokens = call("POST", "/api/v1/auth/token/refresh", {"refreshToken": tokens["refreshToken"]}, api="07")
call("POST", "/api/v1/auth/logout", {"refreshToken": tokens["refreshToken"]}, expected=204, api="08")
call("GET", "/api/v1/users/me", bearer=tokens["accessToken"], expected=401)
ut = login(email, password)["accessToken"]
other = login(email, password)["accessToken"]
sessions = call("GET", "/api/v1/users/me/sessions", bearer=ut, api="21")
sid = next(s["sessionId"] for s in sessions if not s["current"])
call("DELETE", "/api/v1/users/me/sessions/" + sid, bearer=ut, expected=204, api="23")
call("GET", "/api/v1/users/me", bearer=other, expected=401)
call("DELETE", "/api/v1/users/me/sessions", bearer=ut, expected=204, api="25")
call("GET", "/api/v1/users/me", bearer=ut, expected=401)
ut = login(email, password)["accessToken"]
new_password = secrets.token_urlsafe(24)
call("POST", "/api/v1/users/me/password", {"currentPassword": password, "newPassword": new_password}, bearer=ut, expected=204, api="12")
call("GET", "/api/v1/users/me", bearer=ut, expected=401)
call("POST", "/api/v1/auth/password-reset-requests", {"email": email}, expected=202, api="09")
call("POST", "/api/v1/auth/password-resets/confirm", {"token": mail_token(email, "reset"), "password": password}, expected=204, api="10")
ut = login(email, password)["accessToken"]
call("GET", "/api/v1/admin/users", bearer=ut, expected=403)
call("GET", "/api/v1/admin/users?size=10", bearer=at, api="27")
base = "/api/v1/admin/users/" + uid
call("GET", base, bearer=at, api="28")
reason = {"reason": "Local acceptance smoke test"}
call("GET", "/api/v1/admin/roles", bearer=at, api="36")
call("GET", base + "/roles", bearer=at, api="39")
call("PUT", base + "/roles/TUTOR", reason, bearer=at, expected=204, api="40")
call("GET", "/api/v1/users/me", bearer=ut, expected=401)
call("DELETE", base + "/roles/TUTOR", reason, bearer=at, expected=204, api="41")
ut = login(email, password)["accessToken"]
call("DELETE", base + "/sessions", reason, bearer=at, expected=204, api="35")
call("GET", "/api/v1/users/me", bearer=ut, expected=401)
basic = "profile-service:" + ENV["IDENTITY_CLIENT_SECRET"]
internal = "/internal/v1/users/" + uid + "/access-context"
assert call("GET", internal, basic=basic, api="45")["accountEnabled"]
call("GET", internal, bearer=at, expected=401)
call("GET", internal, basic="profile-service:wrong", expected=401)
call("POST", base + "/lock", reason, bearer=at, expected=204, api="29")
assert not call("GET", internal, basic=basic)["accountEnabled"]
call("POST", "/api/v1/auth/login", {"email": email, "password": password}, expected=401)
call("POST", base + "/unlock", reason, bearer=at, expected=204, api="30")
login(email, password)
call("POST", "/api/v1/admin/users/" + admin["userId"] + "/lock", reason, bearer=at, expected=409)
call("GET", "/.well-known/jwks.json")
covered = sorted({r["api"] for r in RESULTS if r["api"]})
assert len(covered) == 24, covered
(ROOT / ".local/smoke-report.json").write_text(json.dumps({"timestamp": time.strftime("%Y-%m-%dT%H:%M:%S%z"), "coveredApiIds": covered, "checks": RESULTS}, indent=2))
print(f"PASS: {len(covered)} selected APIs, {len(RESULTS)} HTTP checks; private credentials and report in .local/")
