#!/usr/bin/env python3
"""Run original 24-API smoke plus 18 non-Google operations. Google needs real client proof."""
import json
from pathlib import Path
import runpy
import secrets
import time

root = Path(__file__).resolve().parents[1]
s = runpy.run_path(str(root / "scripts/smoke-local.py"))
call, login, register, mail_token = (s[k] for k in ("call", "login", "register", "mail_token"))
admin, at = s["admin"], s["at"]
email, password = "extended-" + secrets.token_hex(6) + "@local.test", secrets.token_urlsafe(24)
uid = register(email, password)
ut = login(email, password)["accessToken"]
name = "learner_" + secrets.token_hex(6)
assert call("GET", "/api/v1/usernames/" + name + "/availability", api="13")["available"]
call("PUT", "/api/v1/users/me/username", {"username": name, "currentPassword": password}, bearer=ut, expected=204, api="14")
ut = login(name, password)["accessToken"]
next_email = "changed-" + secrets.token_hex(6) + "@local.test"
call("POST", "/api/v1/users/me/email-change-requests", {"email": next_email, "currentPassword": password}, bearer=ut, expected=202, api="15")
call("POST", "/api/v1/users/me/email-change-requests/resend", bearer=ut, expected=202, api="17")
call("POST", "/api/v1/users/me/email-changes/confirm", {"token": mail_token(next_email, "confirm email change")}, bearer=ut, expected=204, api="16")
email = next_email
ut = login(email, password)["accessToken"]
call("GET", "/api/v1/users/me/auth-accounts", bearer=ut, api="18")
other = login(email, password)["accessToken"]
sessions = call("GET", "/api/v1/users/me/sessions", bearer=ut)
sid = next(v["sessionId"] for v in sessions if v["current"])
call("GET", "/api/v1/users/me/sessions/" + sid, bearer=ut, api="22")
call("DELETE", "/api/v1/users/me/sessions/others", bearer=ut, expected=204, api="24")
call("GET", "/api/v1/users/me", bearer=other, expected=401)
base = "/api/v1/admin/users/" + uid
reason = {"reason": "Extended local smoke"}
call("GET", base + "/sessions", bearer=at, api="33")
call("DELETE", base + "/sessions/" + sid, reason, bearer=at, expected=204, api="34")
ut = login(email, password)["accessToken"]
call("POST", "/api/v1/users/me/disable", {"currentPassword": password}, bearer=ut, expected=204, api="26")
call("POST", base + "/enable", reason, bearer=at, expected=204, api="32")
call("POST", base + "/disable", reason, bearer=at, expected=204, api="31")
call("POST", base + "/enable", reason, bearer=at, expected=204)
call("GET", "/api/v1/admin/roles/TUTOR", bearer=at, api="37")
call("GET", "/api/v1/admin/permissions", bearer=at, api="38")
call("GET", "/api/v1/admin/roles/TUTOR/permissions", bearer=at, api="42")
permission = "/api/v1/admin/roles/TUTOR/permissions/identity.users.read"
call("PUT", permission, reason, bearer=at, expected=204, api="43")
call("DELETE", permission, reason, bearer=at, expected=204, api="44")
covered = sorted({r["api"] for r in s["RESULTS"] if r["api"]})
assert len(covered) == 42, covered
report = {"timestamp": time.strftime("%Y-%m-%dT%H:%M:%S%z"), "coveredApiIds": covered,
          "notRunWithRealGoogle": ["06", "19", "20"], "checks": s["RESULTS"]}
(root / ".local/smoke-remaining-report.json").write_text(json.dumps(report, indent=2))
print(f"PASS: {len(covered)} APIs, {len(s['RESULTS'])} HTTP checks. Google 06/19/20: signed test JWT only, not real Google.")
