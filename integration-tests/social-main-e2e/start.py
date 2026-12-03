import base64
from getpass import getpass
import hashlib
import json
import os
import secrets
import shutil
import smtplib
import ssl
import subprocess
import sys
import tempfile
import time
import urllib.request
import uuid
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa

ROOT = Path(__file__).resolve().parents[2]
LOGS = Path(tempfile.gettempdir()) / "tutornet-social-main-runtime"
LOGS.mkdir(exist_ok=True)
ISSUER = "http://127.0.0.1:18080"
JWKS = ISSUER + "/.well-known/jwks.json"
PORTS = {"identity": 18080, "profile": 18083, "feed": 18084, "social-content": 18085,
         "social-graph": 18086, "messaging": 18087, "notification": 18088, "gateway": 18589}
private_key = LOGS / "identity-private.pem"
public_key = LOGS / "identity-public.pem"
credentials_path = LOGS / "local-credentials.json"
gmail = '--gmail' in sys.argv[1:]
target = [arg for arg in sys.argv[1:] if arg != '--gmail']
if gmail and target != ['identity']:
    raise SystemExit('Use: python integration-tests/social-main-e2e/start.py identity --gmail')
if target:
    unknown = set(target).difference(PORTS)
    if unknown:
        raise SystemExit(f"Unknown service: {sorted(unknown)}")
    key = serialization.load_pem_private_key(private_key.read_bytes(), password=None)
    credentials = json.loads(credentials_path.read_text())
else:
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    private_key.write_bytes(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    public_key.write_bytes(key.public_key().public_bytes(serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo))
    credentials = {"profile": secrets.token_urlsafe(36), "mail": base64.b64encode(secrets.token_bytes(32)).decode()}
    credentials_path.write_text(json.dumps(credentials))
secret = credentials["profile"]
kid = "social-main-e2e"
b64 = lambda raw: base64.urlsafe_b64encode(raw).rstrip(b"=").decode()
signing_input = ".".join(b64(json.dumps(value).encode()) for value in [
    {"alg": "RS256", "kid": kid, "typ": "at+jwt"},
    {"iss": ISSUER, "aud": ["tutornet-api"], "sub": str(uuid.uuid4()), "client_id": "feed-service",
     "scope": "profile.feed-author.read", "iat": int(time.time()), "exp": int(time.time()) + 7200},
]).encode()
machine_token = signing_input.decode() + "." + b64(key.sign(signing_input, padding.PKCS1v15(), hashes.SHA256()))
common = {
    "SPRING_PROFILES_ACTIVE": "test", "SERVER_ADDRESS": "127.0.0.1",
    "DB_POOL_MAX_SIZE": "4", "DB_POOL_MIN_IDLE": "1",
    "KAFKA_BOOTSTRAP_SERVERS": "127.0.0.1:19094", "KAFKA_SECURITY_PROTOCOL": "PLAINTEXT",
    "SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
    "SPRING_KAFKA_CONSUMER_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
    "SPRING_KAFKA_PRODUCER_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
    "SPRING_KAFKA_ADMIN_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
    "JWT_ISSUER_URI": ISSUER, "JWT_JWK_SET_URI": JWKS, "JWT_AUDIENCE": "tutornet-api",
    "IDENTITY_ISSUER": ISSUER, "IDENTITY_JWKS_URI": JWKS, "IDENTITY_AUDIENCE": "tutornet-api",
    "SECURITY_MODE": "JWT", "PLATFORM_SECURITY_MODE": "JWT",
}
s3 = {
    "S3_ENDPOINT": "http://127.0.0.1:19000", "S3_PUBLIC_ENDPOINT": "http://127.0.0.1:19000",
    "S3_ACCESS_KEY": "a04_minio", "S3_SECRET_KEY": "a04_minio_only_password",
    "S3_PATH_STYLE_ACCESS": "true", "S3_CREATE_BUCKET": "true",
}
db = lambda port, name, user: {"DB_URL": f"jdbc:postgresql://127.0.0.1:{port}/{name}",
                               "DB_USERNAME": user, "DB_PASSWORD": user + "_only"}
overrides = {
    "identity": {
        **db(15432, "identity_e2e", "identity_e2e"), "SMTP_HOST": "127.0.0.1", "SMTP_PORT": "11025", "MANAGEMENT_HEALTH_MAIL_ENABLED": "false",
        "IDENTITY_AUTH_ENABLED": "true", "IDENTITY_AUTH_ISSUER": ISSUER, "IDENTITY_KEY_ID": kid,
        "IDENTITY_AUTH_MAIL_FROM": "identity@example.test", "IDENTITY_VERIFICATION_URL": ISSUER + "/test",
        "IDENTITY_RESET_URL": ISSUER + "/test", "IDENTITY_PRIVATE_KEY": str(private_key), "IDENTITY_PUBLIC_KEY": str(public_key),
        "IDENTITY_MAIL_ENCRYPTION_KEY": credentials["mail"], "IDENTITY_PROVISIONING_ENABLED": "true",
        "IDENTITY_INTEGRATION_ENABLED": "true", "IDENTITY_INTEGRATION_CLIENT_ID": "profile-service",
        "IDENTITY_INTEGRATION_SECRET_HASH": "{sha256}" + hashlib.sha256(secret.encode()).hexdigest(),
        "PLATFORM_MESSAGING_KAFKA_ENABLED": "true", "PLATFORM_MESSAGING_OUTBOX_ENABLED": "true",
        "PLATFORM_SECURITY_MODE": "PERMIT_ALL",
    },
    "profile": {
        **db(15433, "profile_e2e", "profile_e2e"), **s3, "S3_BUCKET": "profile-social-main",
        "IDENTITY_BASE_URL": ISSUER, "IDENTITY_CLIENT_ID": "profile-service", "IDENTITY_CLIENT_SECRET": secret,
        "PLATFORM_MESSAGING_KAFKA_ENABLED": "true", "PLATFORM_MESSAGING_OUTBOX_ENABLED": "true",
    },
    "feed": {"SPRING_APPLICATION_JSON": json.dumps({"feed": {"integration": {
             "profile-base-url": "http://127.0.0.1:18083", "profile-token": machine_token}}})},
    "social-content": {**s3, "PLATFORM_MESSAGING_KAFKA_ENABLED": "true", "S3_ENABLED": "true", "S3_BUCKET": "content-social-main"},
    "social-graph": {"NEO4J_PROJECTION_ENABLED": "true", "NEO4J_HTTP_ENDPOINT": "http://127.0.0.1:17474",
                     "SOCIAL_GRAPH_PROFILE_URL": f"http://127.0.0.1:{PORTS['profile']}",
                     "NEO4J_USERNAME": "neo4j", "NEO4J_PASSWORD": "social_graph_e2e"},
    "notification": {"KAFKA_ENABLED": "true", "INBOX_ENABLED": "true"},
}
routes = []
def route(app, id, path, methods, public=False):
    routes.append({"id": id, "path": path, "methods": methods.split(), "target": f"http://127.0.0.1:{PORTS[app]}",
                   "public-route": public, "relay-token": not public, "limit": 240, "window-ms": 60000})
for name in ("register", "login", "token/refresh", "logout", "verification/confirm", "email-verifications/confirm"):
    route("identity", "identity-" + name.replace("/", "-"), "/api/v1/auth/" + name, "POST", True)
route("identity", "identity-me", "/api/v1/users/me", "GET")
for path, methods in [("profiles/me", "GET PATCH"), ("profiles/me/avatar", "PUT DELETE"),
                      ("profiles/{userId}/avatar", "GET"), ("profiles/{userId}/summary", "GET"),
                      ("tutors/{userId}", "GET"), ("profiles/me/educations", "GET POST"), ("locations", "GET")]:
    route("profile", "profile-" + str(len(routes)), "/api/v1/" + path, methods)
route("social-content", "posts", "/api/v1/posts", "POST")
route("social-content", "post", "/api/v1/posts/{postId}", "GET PUT DELETE")
route("social-content", "post-like", "/api/v1/posts/{postId}/like", "PUT DELETE")
route("social-content", "post-comments", "/api/v1/posts/{postId}/comments", "GET POST")
route("social-content", "comment", "/api/v1/comments/{commentId}", "DELETE")
route("social-content", "comment-like", "/api/v1/comments/{commentId}/like", "PUT DELETE")
route("social-content", "post-image", "/api/v1/posts/{postId}/image-url", "GET")
route("social-content", "image-upload", "/api/v1/images/upload-url", "POST")
route("social-graph", "following", "/api/v1/me/following/{userId}", "PUT DELETE")
route("social-graph", "suggestions", "/api/v1/me/suggestions", "GET")
route("feed", "feed", "/api/v1/feed", "GET")
gateway = {"gateway": {"issuer": ISSUER, "jwks": JWKS, "audience": "tutornet-api",
                        "key-secret": secrets.token_hex(32), "routes": routes, "origins": ["http://127.0.0.1:15174"]},
           "spring.cloud.gateway.server.webflux.httpclient.response-timeout": "30s",
           "spring": {"data": {"redis": {"host": "127.0.0.1", "port": 16379}}}}

def start(name):
    if name == "gateway":
        location = ROOT / "gateway/api-gateway"
        env = {**common, "SPRING_PROFILES_ACTIVE": "local-test", "SPRING_APPLICATION_JSON": json.dumps(gateway)}
    else:
        location = ROOT / "services" / (name + "-service")
        env = {**common, **db(15434, name.replace("social-", "") + "_e2e", "social_e2e"), **overrides.get(name, {})}
    candidates = [p for p in (location / "target").glob("*.jar") if p.name.endswith("SNAPSHOT.jar")]
    if len(candidates) != 1:
        raise RuntimeError(f"{name} jar not found in {location}")
    port = str(PORTS[name])
    stdout = (LOGS / f"{name}.log").open("wb")
    java = str(Path(os.environ["JAVA_HOME"]) / "bin" / "java.exe") if os.environ.get("JAVA_HOME") else shutil.which("java")
    env.update({"SERVER_PORT": port, "APP_PORT": port, "LOG_FILE": str(LOGS / f"{name}.application.log")})
    args = [java, "-Xms64m", "-Xmx256m", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-jar", str(candidates[0])]
    proc = subprocess.Popen(args, env={**os.environ, **env}, cwd=location, stdout=stdout,
                            stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    stdout.close()
    return proc

def gmail_settings():
    if not sys.stdin.isatty():
        raise SystemExit("Run Gmail setup in an interactive PowerShell window.")
    try:
        sender = input("Gmail address used to send mail: ").strip()
    except EOFError:
        raise SystemExit("Open PowerShell directly to enter the Gmail credentials.")
    if not sender.lower().endswith(("@gmail.com", "@googlemail.com")) or sender.startswith("@"):
        raise SystemExit("Enter a personal Gmail sender address.")
    password = "".join(getpass("Google App Password (hidden): ").split())
    if len(password) != 16:
        raise SystemExit("Enter the 16-character Google App Password.")

    try:
        with smtplib.SMTP("smtp.gmail.com", 587, timeout=15) as smtp:
            smtp.starttls(context=ssl.create_default_context())
            smtp.login(sender, password)
    except (smtplib.SMTPException, OSError):
        raise SystemExit("Gmail SMTP authentication did not pass. Identity is still using its previous configuration.")

    return {
        "SMTP_HOST": "smtp.gmail.com",
        "SMTP_PORT": "587",
        "SMTP_AUTH": "true",
        "SMTP_STARTTLS": "true",
        "SMTP_USERNAME": sender,
        "SMTP_PASSWORD": password,
        "IDENTITY_AUTH_MAIL_FROM": sender,
        "IDENTITY_VERIFICATION_URL": "http://127.0.0.1:15174/verify/result",
        "SPRING_APPLICATION_JSON": json.dumps(
            {"spring": {"mail": {"properties": {"mail.smtp.ssl.checkserveridentity": "true"}}}}
        ),
    }


def stop_local_identity():
    jar = ROOT / "services/identity-service/target/identity-service-0.1.0-SNAPSHOT.jar"
    if not jar.is_file():
        raise SystemExit("Build the local Identity JAR before switching mail providers.")
    pending = subprocess.check_output(
        ["docker", "exec", "tutornet-social-main-identity-postgres-1", "psql", "-U", "identity_e2e",
         "-d", "identity_e2e", "-Atc", "select count(*) from identity_mail_deliveries where expires_at > now()"],
        text=True,
    ).strip()
    if pending != "0":
        raise SystemExit("Mail from the previous local session is still queued. Let Mailpit finish before switching.")

    check = """
$ErrorActionPreference = 'Stop'
$listeners = @(Get-NetTCPConnection -State Listen -LocalPort 18080 -ErrorAction SilentlyContinue)
foreach ($processId in ($listeners.OwningProcess | Sort-Object -Unique)) {
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
    if ($process.Name -ne 'java.exe' -or [string]::IsNullOrWhiteSpace($process.CommandLine) -or
        $process.CommandLine.IndexOf($env:TUTORNET_LOCAL_IDENTITY_JAR, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw 'Port 18080 is occupied by a process outside the TutorNet local Identity runner.'
    }
}
foreach ($processId in ($listeners.OwningProcess | Sort-Object -Unique)) {
    Stop-Process -Id $processId
    Wait-Process -Id $processId -Timeout 15 -ErrorAction SilentlyContinue
}
"""
    shell = shutil.which("pwsh") or shutil.which("powershell")
    if not shell:
        raise SystemExit("Use the local Windows PowerShell runner to switch Identity.")
    subprocess.run(
        [shell, "-NoProfile", "-Command", check],
        check=True,
        env={**os.environ, "TUTORNET_LOCAL_IDENTITY_JAR": str(jar)},
    )


if gmail:
    overrides["identity"].update(gmail_settings())
    stop_local_identity()
    print("Gmail SMTP authentication passed. Starting local Identity.", flush=True)

processes = {}
try:
    for name in target or ("identity", "profile", "social-content", "social-graph", "gateway", "messaging", "notification", "feed"):
        if name == "feed" and os.environ.get("SOCIAL_FEED_BUILD_LOG"):
            log = Path(os.environ["SOCIAL_FEED_BUILD_LOG"])
            deadline = time.monotonic() + 180
            while time.monotonic() < deadline:
                if log.exists():
                    contents = log.read_text(errors="replace")
                    if "BUILD FAILURE" in contents:
                        raise RuntimeError(f"Feed package failed; see {log}")
                    if "BUILD SUCCESS" in contents:
                        break
                time.sleep(1)
            else:
                raise RuntimeError(f"Timed out waiting for Feed package; see {log}")
        processes[name] = start(name)
    pid_path = LOGS / "processes.json"
    pids = json.loads(pid_path.read_text()) if target and pid_path.exists() else {}
    pids.update({name: p.pid for name, p in processes.items()})
    pid_path.write_text(json.dumps(pids))
    pending = set(processes)
    deadline = time.monotonic() + 300
    failed = []
    while pending and time.monotonic() < deadline:
        for name in list(pending):
            if processes[name].poll() is not None:
                failed.append(name)
                pending.remove(name)
                print(f"{name}: exited; see {LOGS / (name + '.log')}", flush=True)
                continue
            try:
                health = "health/readiness" if name == "gateway" else "health"
                with urllib.request.urlopen(f"http://127.0.0.1:{PORTS[name]}/actuator/{health}", timeout=8) as response:
                    if response.status == 200:
                        pending.remove(name)
                        print(f"{name}: UP", flush=True)
            except OSError:
                pass
        time.sleep(1)
    if pending or failed:
        raise RuntimeError(f"Not ready: {sorted(pending)}, exited: {sorted(failed)}; logs in {LOGS}")
    print(f"Ready: {LOGS}", flush=True)
except KeyboardInterrupt:
    for proc in processes.values():
        if proc.poll() is None:
            proc.terminate()
    raise
