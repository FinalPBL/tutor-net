import base64
import hashlib
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
from urllib.error import URLError
from urllib.request import urlopen

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa

ROOT = Path(__file__).resolve().parents[2]
LOGS = Path(tempfile.gettempdir()) / "tutornet-identity-become-tutor"
PORTS = {"identity": 48080, "profile": 48083, "gateway": 48589}
ISSUER = f"http://127.0.0.1:{PORTS['identity']}"
JWKS = ISSUER + "/.well-known/jwks.json"


def local_settings():
    LOGS.mkdir(exist_ok=True)
    private_path = LOGS / "identity-private.pem"
    public_path = LOGS / "identity-public.pem"
    credentials_path = LOGS / "local-credentials.json"
    if not private_path.exists():
        key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        private_path.write_bytes(key.private_bytes(
            serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption(),
        ))
    if not public_path.exists():
        key = serialization.load_pem_private_key(private_path.read_bytes(), password=None)
        public_path.write_bytes(key.public_key().public_bytes(
            serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo,
        ))
    if not credentials_path.exists():
        credentials_path.write_text(json.dumps({
            "profile": secrets.token_urlsafe(36),
            "mail": base64.b64encode(secrets.token_bytes(32)).decode("ascii"),
        }), encoding="utf-8")
    credentials = json.loads(credentials_path.read_text(encoding="utf-8"))
    return private_path, public_path, credentials


def gateway_config():
    routes = []

    def route(service, path, methods, *, public=False, role=None):
        routes.append({
            "id": f"{service}-{len(routes) + 1}", "path": "/api/v1/" + path, "methods": methods.split(),
            "target": f"http://127.0.0.1:{PORTS[service]}", "public-route": public,
            "relay-token": not public, "limit": 120, "window-ms": 60000,
            **({"role": role} if role else {}),
        })

    for action in ("register", "login", "token/refresh", "logout", "verification/request", "verification/confirm",
                   "email-verifications/confirm", "email-verifications/resend"):
        route("identity", "auth/" + action, "POST", public=True)
    route("identity", "users/me", "GET")
    for path, methods in (
        ("profiles/me", "GET PATCH"), ("profiles/me/avatar", "PUT DELETE"),
        ("profiles/{userId}/avatar", "GET"), ("profiles/me/educations", "GET POST"),
        ("profiles/me/educations/{id}", "GET PATCH DELETE"), ("locations", "GET"),
        ("profiles/me/tutor/verification-requests", "POST"),
        ("profiles/me/tutor/certificates", "GET POST"), ("profiles/me/tutor/certificates/{id}", "GET PATCH DELETE"),
        ("profiles/me/tutor/certificates/{id}/file", "PUT"),
        ("profiles/me/tutor/certificates/{id}/verification-requests", "POST"),
        ("profiles/me/tutor/experiences", "GET POST"), ("profiles/me/tutor/experiences/{id}", "GET PATCH DELETE"),
        ("profiles/me/tutor/rates", "GET"), ("profiles/me/tutor/rates/{billingUnit}", "PUT DELETE"),
        ("profiles/me/tutor/teaching-areas", "GET PUT"), ("tutors/{userId}", "GET"),
        ("tutors/{userId}/certificates/{id}/file", "GET"),
    ):
        route("profile", path, methods)
    for path, methods in (
        ("profiles", "GET"), ("profiles/{userId}", "GET"), ("tutors/{userId}/verification", "POST"),
        ("certificates", "GET"), ("certificates/{id}", "GET"), ("certificates/{id}/verification", "POST"),
    ):
        route("profile", "admin/" + path, methods, role="ADMIN")
    return {
        "gateway": {"issuer": ISSUER, "jwks": JWKS, "audience": "tutornet-api",
                    "key-secret": secrets.token_hex(32), "routes": routes, "origins": ["http://127.0.0.1:45174"]},
        "spring.cloud.gateway.server.webflux.httpclient.response-timeout": "30s",
        "spring": {"data": {"redis": {"host": "127.0.0.1", "port": 46379}}},
    }


def environment(name, private_key, public_key, credentials):
    common = {
        "SERVER_ADDRESS": "127.0.0.1", "SERVER_PORT": str(PORTS[name]), "APP_PORT": str(PORTS[name]),
        "SPRING_PROFILES_ACTIVE": "test", "DB_POOL_MAX_SIZE": "4", "DB_POOL_MIN_IDLE": "1",
        "KAFKA_BOOTSTRAP_SERVERS": "127.0.0.1:49094", "KAFKA_SECURITY_PROTOCOL": "PLAINTEXT",
        "SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
        "SPRING_KAFKA_CONSUMER_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
        "SPRING_KAFKA_PRODUCER_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
        "SPRING_KAFKA_ADMIN_PROPERTIES_SECURITY_PROTOCOL": "PLAINTEXT",
        "JWT_ISSUER_URI": ISSUER, "JWT_JWK_SET_URI": JWKS, "JWT_AUDIENCE": "tutornet-api",
        "IDENTITY_ISSUER": ISSUER, "IDENTITY_JWKS_URI": JWKS, "IDENTITY_AUDIENCE": "tutornet-api",
        "SECURITY_MODE": "JWT", "PLATFORM_SECURITY_MODE": "JWT",
        "LOGGING_FILE_NAME": str(LOGS / f"{name}.application.log"),
    }
    if name == "gateway":
        return {**common, "SPRING_PROFILES_ACTIVE": "local-test", "SPRING_APPLICATION_JSON": json.dumps(gateway_config())}
    database_port = 46432 if name == "identity" else 46433
    database = f"{name}_e2e"
    common.update(DB_URL=f"jdbc:postgresql://127.0.0.1:{database_port}/{database}",
                  DB_USERNAME=database, DB_PASSWORD=database + "_only")
    if name == "identity":
        return {
            **common, "SMTP_HOST": "127.0.0.1", "SMTP_PORT": "41025", "REDIS_PORT": "46379",
            "MANAGEMENT_HEALTH_MAIL_ENABLED": "false", "IDENTITY_AUTH_ENABLED": "true",
            "IDENTITY_AUTH_ISSUER": ISSUER, "IDENTITY_KEY_ID": "identity-become-tutor-e2e",
            "IDENTITY_AUTH_MAIL_FROM": "identity@example.test", "IDENTITY_VERIFICATION_URL": ISSUER + "/test",
            "IDENTITY_RESET_URL": ISSUER + "/test", "IDENTITY_PRIVATE_KEY": str(private_key),
            "IDENTITY_PUBLIC_KEY": str(public_key), "IDENTITY_MAIL_ENCRYPTION_KEY": credentials["mail"],
            "IDENTITY_PROVISIONING_ENABLED": "true", "IDENTITY_INTEGRATION_ENABLED": "true",
            "IDENTITY_INTEGRATION_CLIENT_ID": "profile-service",
            "IDENTITY_INTEGRATION_SECRET_HASH": "{sha256}" + hashlib.sha256(credentials["profile"].encode()).hexdigest(),
            "PLATFORM_MESSAGING_KAFKA_ENABLED": "true", "PLATFORM_MESSAGING_OUTBOX_ENABLED": "true",
            "IDENTITY_TUTOR_VERIFICATION_ENABLED": "true", "INBOX_ENABLED": "true",
            "PLATFORM_SECURITY_MODE": "PERMIT_ALL",
        }
    return {
        **common, "S3_ENDPOINT": "http://127.0.0.1:49000", "S3_PUBLIC_ENDPOINT": "http://127.0.0.1:49000",
        "S3_ACCESS_KEY": "a04_minio", "S3_SECRET_KEY": "a04_minio_only_password",
        "S3_PATH_STYLE_ACCESS": "true", "S3_CREATE_BUCKET": "true", "S3_BUCKET": "profile-become-tutor",
        "IDENTITY_BASE_URL": ISSUER, "IDENTITY_CLIENT_ID": "profile-service",
        "IDENTITY_CLIENT_SECRET": credentials["profile"],
        "PLATFORM_MESSAGING_KAFKA_ENABLED": "true", "PLATFORM_MESSAGING_OUTBOX_ENABLED": "true",
    }


def start(name, settings):
    module = ROOT / ("gateway/api-gateway" if name == "gateway" else f"services/{name}-service")
    jars = list((module / "target").glob("*SNAPSHOT.jar"))
    if len(jars) != 1:
        raise RuntimeError(f"Expected one executable JAR in {module / 'target'}")
    env = environment(name, *settings)
    java_name = "java.exe" if os.name == "nt" else "java"
    java = str(Path(os.environ["JAVA_HOME"]) / "bin" / java_name) if os.environ.get("JAVA_HOME") else shutil.which("java")
    if not java:
        raise RuntimeError("Set JAVA_HOME to JDK 21")
    with (LOGS / f"{name}.log").open("wb") as stdout:
        return subprocess.Popen(
            [java, "-Xms32m", "-Xmx200m", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1",
             "-XX:+UseSerialGC", "-jar", str(jars[0])],
            env={**os.environ, **env}, cwd=module, stdout=stdout, stderr=subprocess.STDOUT,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )


def main():
    for port in PORTS.values():
        with socket.socket() as sock:
            sock.settimeout(0.5)
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise SystemExit(f"Become a Tutor port {port} is already in use.")
    settings = local_settings()
    processes = {}
    try:
        for name in PORTS:
            processes[name] = start(name, settings)
        (LOGS / "processes.json").write_text(json.dumps({name: process.pid for name, process in processes.items()}))
        pending = set(processes)
        deadline = time.monotonic() + 240
        while pending and time.monotonic() < deadline:
            for name in tuple(pending):
                if processes[name].poll() is not None:
                    raise RuntimeError(f"{name} exited; see {LOGS / (name + '.log')}")
                suffix = "/readiness" if name == "gateway" else ""
                try:
                    with urlopen(f"http://127.0.0.1:{PORTS[name]}/actuator/health{suffix}", timeout=4) as response:
                        if response.status == 200:
                            pending.remove(name)
                            print(f"{name}: UP", flush=True)
                except (OSError, URLError):
                    continue
            time.sleep(1)
        if pending:
            raise RuntimeError(f"Timed out starting {', '.join(sorted(pending))}; see {LOGS}")
    except BaseException:
        for process in processes.values():
            if process.poll() is None:
                process.terminate()
        raise


if __name__ == "__main__":
    main()
