import base64
import json
import os
import re
import signal
import shutil
import subprocess
import time
import uuid
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urlsplit

import jwt
import psycopg
import pytest
import requests
from kafka import KafkaConsumer, KafkaProducer
from kafka.admin import KafkaAdminClient, NewTopic
from kafka.errors import TopicAlreadyExistsError


IDENTITY = os.getenv("A04_IDENTITY_URL", "http://127.0.0.1:18080")
PROFILE = os.getenv("A04_PROFILE_URL", "http://127.0.0.1:18083")
KAFKA = os.getenv("A04_KAFKA", "127.0.0.1:19094")
MAILPIT = os.getenv("A04_MAILPIT_URL", "http://127.0.0.1:18025")
IDENTITY_DB_PORT = os.getenv("A04_IDENTITY_DB_PORT", "15432")
PROFILE_DB_PORT = os.getenv("A04_PROFILE_DB_PORT", "15433")
TOPIC = "identity.user-events.v1"
DLT = TOPIC + ".DLT"
PASSWORD = "A strong passphrase 2026!"
COMPOSE_PROJECT = os.getenv("A04_COMPOSE_PROJECT")
COMPOSE_FILE = os.getenv("A04_COMPOSE_FILE")
PROFILE_PID = os.getenv("A04_PROFILE_PID")
PROFILE_JAR = os.getenv("A04_PROFILE_JAR")
PROFILE_STDOUT = os.getenv("A04_PROFILE_STDOUT")
PROFILE_STDERR = os.getenv("A04_PROFILE_STDERR")
EVIDENCE_DIR = os.getenv("A04_EVIDENCE_DIR")
_restarted_profile = None
_restarted_stdout = None
_restarted_stderr = None


class ProcessTerminationError(RuntimeError):
    """Raised when a tracked process cannot be safely terminated."""


def _is_windows():
    return os.name == "nt"


def _termination_command(pid):
    """Return the platform command used for an externally-owned process."""
    if _is_windows():
        return ["taskkill", "/PID", str(pid), "/T", "/F"]
    return ["kill", "-TERM", str(pid)]


def _process_command_line(pid):
    """Read a process command line without assuming a third-party package."""
    if _is_windows():
        jcmd = shutil.which("jcmd")
        if not jcmd:
            raise ProcessTerminationError("jcmd is required to validate the Windows Profile JVM PID")
        result = subprocess.run(
            [jcmd, str(pid), "VM.command_line"],
            capture_output=True,
            text=True,
            timeout=10,
        )
        if result.returncode != 0:
            powershell = shutil.which("pwsh") or shutil.which("powershell.exe")
            if not powershell:
                raise ProcessTerminationError(f"Unable to inspect Profile JVM PID {pid}: {result.stderr.strip()}")
            fallback = subprocess.run(
                [powershell, "-NoProfile", "-Command", f"(Get-CimInstance Win32_Process -Filter 'ProcessId = {pid}').CommandLine"],
                capture_output=True,
                text=True,
                timeout=10,
            )
            if fallback.returncode != 0 or not fallback.stdout.strip():
                raise ProcessTerminationError(f"Unable to inspect Profile JVM PID {pid}: {result.stderr.strip()}")
            return fallback.stdout
        return result.stdout
    command_line = Path(f"/proc/{pid}/cmdline")
    try:
        return command_line.read_bytes().replace(b"\0", b" ").decode(errors="replace")
    except FileNotFoundError as exc:
        raise ProcessTerminationError(f"Profile JVM PID {pid} is no longer present") from exc


def _validate_external_profile_pid(pid, expected_jar):
    try:
        numeric_pid = int(pid)
    except (TypeError, ValueError) as exc:
        raise ProcessTerminationError(f"Invalid Profile JVM PID: {pid}") from exc
    if numeric_pid <= 0 or not expected_jar:
        raise ProcessTerminationError(f"Invalid Profile JVM process identity: pid={pid}, jar={expected_jar}")
    command_line = _process_command_line(numeric_pid)
    if "java" not in command_line.lower() or os.path.basename(expected_jar).lower() not in command_line.lower():
        raise ProcessTerminationError(f"PID {numeric_pid} is not the expected Profile JVM")
    return numeric_pid


def _wait_for_pid_exit(pid, timeout=20):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if not Path(f"/proc/{pid}").exists():
            return True
        time.sleep(0.2)
    return not Path(f"/proc/{pid}").exists()


def terminate_owned_process(process, timeout=20):
    """Terminate and reap a Python-owned Popen, closing its redirected handles."""
    if process is None:
        return
    try:
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=timeout)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=timeout)
    finally:
        for stream in (getattr(process, "stdout", None), getattr(process, "stderr", None)):
            if stream is not None:
                stream.close()


def terminate_external_profile(pid, expected_jar, timeout=20):
    """Safely terminate the Profile JVM started outside Python."""
    try:
        numeric_pid = _validate_external_profile_pid(pid, expected_jar)
    except ProcessTerminationError as exc:
        if "no longer present" in str(exc):
            return
        raise
    if _is_windows():
        result = subprocess.run(_termination_command(numeric_pid), capture_output=True, text=True, timeout=timeout)
        if result.returncode != 0:
            raise ProcessTerminationError(f"taskkill failed for Profile JVM PID {numeric_pid}: {result.stderr.strip()}")
        return

    try:
        os.kill(numeric_pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    if _wait_for_pid_exit(numeric_pid, timeout):
        return
    os.kill(numeric_pid, signal.SIGKILL)
    if not _wait_for_pid_exit(numeric_pid, timeout):
        raise ProcessTerminationError(f"Profile JVM PID {numeric_pid} did not terminate after SIGKILL")


def wait_for(url, timeout=120):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        try:
            response = requests.get(url, timeout=2)
            if response.status_code == 200:
                return response
            last = response.status_code
        except requests.RequestException as exc:
            last = exc
        time.sleep(1)
    raise AssertionError(f"service did not become ready: {url}; last={last}")


def post(url, payload, **kwargs):
    response = requests.post(url, json=payload, timeout=15, **kwargs)
    assert response.status_code < 400, f"POST {urlsplit(url).path}: status={response.status_code}; body=[REDACTED]"
    return response


def assert_http_status(response, expected, method, url):
    """Assert status without allowing response bodies or signed URLs into pytest output."""
    assert response.status_code == expected, f"{method} {urlsplit(url).path}: expected_status={expected} actual_status={response.status_code}; body=[REDACTED]"


def assert_http_status_range(response, minimum, maximum, method, url):
    """Assert a status range without exposing response payloads."""
    assert minimum <= response.status_code < maximum, f"{method} {urlsplit(url).path}: expected_status_range=[{minimum},{maximum}); actual_status={response.status_code}; body=[REDACTED]"


def db(service):
    if service == "identity":
        return psycopg.connect(f"host=127.0.0.1 port={IDENTITY_DB_PORT} dbname=identity_e2e user=identity_e2e password=identity_e2e_only")
    return psycopg.connect(f"host=127.0.0.1 port={PROFILE_DB_PORT} dbname=profile_e2e user=profile_e2e password=profile_e2e_only")


def wait_db(timeout=40):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        try:
            with db("profile") as connection, connection.cursor() as cur:
                cur.execute("select 1")
                return
        except psycopg.Error as exc:
            last = exc
        time.sleep(1)
    raise AssertionError(f"Profile PostgreSQL did not recover: {last}")


def compose(*args, timeout=30):
    assert COMPOSE_PROJECT and COMPOSE_FILE
    result = subprocess.run(
        ["docker", "compose", "-p", COMPOSE_PROJECT, "-f", COMPOSE_FILE, *args],
        capture_output=True,
        text=True,
        timeout=timeout,
    )
    assert result.returncode == 0, result.stdout + result.stderr
    return result


def stop_profile_process():
    global _restarted_profile, _restarted_stdout, _restarted_stderr
    if _restarted_profile is not None:
        terminate_owned_process(_restarted_profile)
        _restarted_profile = None
        _restarted_stdout = None
        _restarted_stderr = None
    if _restarted_stdout is not None:
        _restarted_stdout.close()
        _restarted_stdout = None
    if _restarted_stderr is not None:
        _restarted_stderr.close()
        _restarted_stderr = None
    assert PROFILE_PID
    terminate_external_profile(PROFILE_PID, PROFILE_JAR, timeout=20)


def restart_profile_process():
    global _restarted_profile, _restarted_stdout, _restarted_stderr
    assert PROFILE_JAR and PROFILE_STDOUT and PROFILE_STDERR
    _restarted_stdout = open(PROFILE_STDOUT, "a", encoding="utf-8")
    _restarted_stderr = open(PROFILE_STDERR, "a", encoding="utf-8")
    _restarted_profile = subprocess.Popen(["java", "-jar", PROFILE_JAR], stdout=_restarted_stdout, stderr=_restarted_stderr, env=os.environ.copy())
    wait_for(PROFILE + "/actuator/health", timeout=120)


def stop_restarted_profile():
    global _restarted_profile, _restarted_stdout, _restarted_stderr
    if _restarted_profile is not None:
        terminate_owned_process(_restarted_profile)
        _restarted_profile = None
        _restarted_stdout = None
        _restarted_stderr = None
    if _restarted_stdout is not None:
        _restarted_stdout.close()
        _restarted_stdout = None
    if _restarted_stderr is not None:
        _restarted_stderr.close()
        _restarted_stderr = None


def producer():
    return KafkaProducer(bootstrap_servers=KAFKA, key_serializer=lambda v: v.encode(), value_serializer=lambda v: json.dumps(v).encode())


def ensure_topic(topic):
    admin = KafkaAdminClient(bootstrap_servers=KAFKA, client_id=f"a04-admin-{uuid.uuid4()}")
    try:
        admin.create_topics([NewTopic(name=topic, num_partitions=1, replication_factor=1)])
    except TopicAlreadyExistsError:
        pass
    finally:
        admin.close()


def wait_for_kafka(timeout=60):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        try:
            ensure_topic(TOPIC)
            return
        except Exception as exc:
            last = exc
        time.sleep(1)
    raise AssertionError(f"Kafka did not become ready: {last}")


def identity_outbox(user_id):
    with db("identity") as connection, connection.cursor() as cur:
        cur.execute(
            "select id::text, topic, message_key, status, payload from platform_outbox_event where message_key=%s",
            (user_id,),
        )
        row = cur.fetchone()
        return None if row is None else {
            "event_id": row[0],
            "topic": row[1],
            "message_key": row[2],
            "status": row[3],
            "payload": row[4],
        }


def wait_for_outbox(user_id, status, timeout=90):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        last = identity_outbox(user_id)
        if last and last["status"] == status:
            return last
        time.sleep(1)
    raise AssertionError(f"Outbox row did not reach {status} for {user_id}: {last}")


def wait_for_outbox_retry_state(user_id, timeout=30):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        last = identity_outbox(user_id)
        if last and last["status"] in ("PENDING", "PROCESSING"):
            return last
        time.sleep(1)
    raise AssertionError(f"Outbox row did not remain retryable for {user_id}: {last}")


def write_evidence(name, value):
    if not EVIDENCE_DIR:
        return
    directory = Path(EVIDENCE_DIR)
    directory.mkdir(parents=True, exist_ok=True)
    (directory / name).write_text(json.dumps(value, indent=2, sort_keys=True), encoding="utf-8")


def consume_event(user_id, event_id, timeout=90):
    deadline = time.monotonic() + timeout
    last = None
    while time.monotonic() < deadline:
        consumer = None
        try:
            consumer = KafkaConsumer(
                TOPIC,
                bootstrap_servers=KAFKA,
                auto_offset_reset="earliest",
                group_id=f"a04-recovery-{uuid.uuid4()}",
                consumer_timeout_ms=1000,
                value_deserializer=lambda v: json.loads(v),
            )
            while time.monotonic() < deadline:
                for records in consumer.poll(timeout_ms=1000).values():
                    for record in records:
                        if record.key.decode() == user_id and record.value.get("eventId") == event_id:
                            return record
        except Exception as exc:
            last = exc
        finally:
            if consumer is not None:
                try:
                    consumer.close()
                except Exception:
                    pass
        time.sleep(1)
    raise AssertionError(f"Kafka did not publish event {event_id} for {user_id}: {last}")


def envelope(user_id, event_type="identity.user.created", event_id=None, full_name=None):
    payload = {"userId": user_id}
    if full_name is not None:
        payload["fullName"] = full_name
    producer_name = "identity-service" if event_type == "identity.user.created" else "a04-legacy-test"
    return {"eventId": str(event_id or uuid.uuid4()), "eventType": event_type, "eventVersion": 1, "producer": producer_name, "occurredAt": datetime.now(timezone.utc).isoformat(), "payload": payload}


def wait_profile(user_id, expected_name=None, timeout=40):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        with db("profile") as connection, connection.cursor() as cur:
            cur.execute("select full_name from user_profiles where user_id=%s", (user_id,))
            row = cur.fetchone()
            if row and (expected_name is None or row[0] == expected_name):
                return row[0]
        time.sleep(1)
    raise AssertionError(f"profile not provisioned for {user_id}")


def register_and_verify():
    email = f"a04-{uuid.uuid4()}@example.test"
    registration = post(IDENTITY + "/api/v1/auth/register", {"email": email, "password": PASSWORD}).json()
    user_id = registration["userId"]
    deadline = time.monotonic() + 30
    token = None
    while time.monotonic() < deadline:
        messages = requests.get(MAILPIT + "/api/v1/messages", timeout=5).json().get("messages", [])
        for message in messages:
            if message.get("To", [{}])[0].get("Address") == email or email in json.dumps(message):
                detail = requests.get(f"{MAILPIT}/api/v1/message/{message['ID']}", timeout=5).json()
                raw = json.dumps(detail)
                match = re.search(r"[#?&]token=([A-Za-z0-9_-]+)", raw)
                if match:
                    token = match.group(1)
                    break
        if token:
            break
        time.sleep(1)
    assert token, "Mailpit did not expose a verification token"
    post(IDENTITY + "/api/v1/auth/verification/confirm", {"token": token})
    tokens = post(IDENTITY + "/api/v1/auth/login", {"email": email, "password": PASSWORD}).json()
    access = tokens["accessToken"]
    jwks_response = requests.get(IDENTITY + "/.well-known/jwks.json", timeout=5)
    assert jwks_response.status_code == 200
    signing_key = jwt.PyJWKClient(IDENTITY + "/.well-known/jwks.json").get_signing_key_from_jwt(access)
    claims = jwt.decode(access, signing_key.key, algorithms=["RS256"], audience="tutornet-api", issuer=os.getenv("A04_ISSUER", "http://127.0.0.1:18080"))
    assert claims["sub"] == user_id
    return user_id, access, tokens["refreshToken"], email


def register_identity_account():
    email = f"a04-outage-{uuid.uuid4()}@example.test"
    registration = post(IDENTITY + "/api/v1/auth/register", {"email": email, "password": PASSWORD}).json()
    return registration["userId"]


@pytest.fixture(scope="session", autouse=True)
def services_ready():
    wait_for(IDENTITY + "/actuator/health")
    wait_for(PROFILE + "/actuator/health")
    wait_for(MAILPIT + "/api/v1/info")


def test_real_identity_outbox_kafka_profile_pending_and_onboarding():
    user_id, token, _, _ = register_and_verify()
    wait_for_outbox(user_id, "PUBLISHED")
    with db("identity") as connection, connection.cursor() as cur:
        cur.execute("select count(*), min(status), min(id::text), min(payload::text) from platform_outbox_event where message_key=%s", (user_id,))
        count, status, event_id, payload = cur.fetchone()
        assert count == 1 and status == "PUBLISHED"
        assert user_id in payload and "email" not in payload and "password" not in payload
    wait_profile(user_id)
    with db("profile") as connection, connection.cursor() as cur:
        cur.execute("select count(*), full_name from user_profiles where user_id=%s group by full_name", (user_id,))
        assert cur.fetchone() == (1, None)
    response = requests.patch(PROFILE + "/api/v1/profiles/me", headers={"Authorization": f"Bearer {token}", "Content-Type": "application/merge-patch+json"}, json={"fullName": "A04 Owner"}, timeout=15)
    assert_http_status(response, 200, "PATCH", PROFILE + "/api/v1/profiles/me")
    assert response.json()["fullName"] == "A04 Owner"
    assert wait_profile(user_id, "A04 Owner") == "A04 Owner"
    avatar_bytes = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
    avatar = requests.put(
        PROFILE + "/api/v1/profiles/me/avatar",
        headers={"Authorization": f"Bearer {token}"},
        files={
            "file": (
                "a04-avatar.png",
                avatar_bytes,
                "image/png",
            )
        },
        timeout=15,
    )
    assert_http_status(avatar, 200, "PUT", PROFILE + "/api/v1/profiles/me/avatar")
    avatar_url = requests.get(
        PROFILE + f"/api/v1/profiles/{user_id}/avatar",
        headers={"Authorization": f"Bearer {token}"},
        timeout=15,
    )
    assert_http_status(avatar_url, 200, "GET", PROFILE + f"/api/v1/profiles/{user_id}/avatar")
    object_url = avatar_url.json()["url"]
    object_response = requests.get(object_url, timeout=15)
    assert_http_status(object_response, 200, "GET", PROFILE + "/api/v1/profiles/{userId}/avatar/object")
    assert object_response.content == avatar_bytes, "GET /avatar/object: body did not match fixture bytes"
    deleted = requests.delete(PROFILE + "/api/v1/profiles/me/avatar", headers={"Authorization": f"Bearer {token}"}, timeout=15)
    assert_http_status(deleted, 204, "DELETE", PROFILE + "/api/v1/profiles/me/avatar")


def test_identity_refresh_rotates_and_rejects_reuse():
    user_id, access, refresh, email = register_and_verify()
    rotated = post(IDENTITY + "/api/v1/auth/refresh", {"refreshToken": refresh}).json()
    assert rotated["accessToken"] and rotated["refreshToken"]
    assert rotated["refreshToken"] != refresh
    me = requests.get(IDENTITY + "/api/v1/auth/me", headers={"Authorization": f"Bearer {rotated['accessToken']}"}, timeout=15)
    assert me.status_code == 200
    assert me.json()["userId"] == user_id
    logout = requests.post(IDENTITY + "/api/v1/auth/logout", json={"refreshToken": rotated["refreshToken"]}, timeout=15)
    assert_http_status(logout, 204, "POST", IDENTITY + "/api/v1/auth/logout")
    revoked_access = requests.get(IDENTITY + "/api/v1/auth/me", headers={"Authorization": f"Bearer {access}"}, timeout=15)
    assert_http_status(revoked_access, 401, "GET", IDENTITY + "/api/v1/auth/me")
    revoked = requests.post(IDENTITY + "/api/v1/auth/refresh", json={"refreshToken": rotated["refreshToken"]}, timeout=15)
    assert_http_status_range(revoked, 400, 600, "POST", IDENTITY + "/api/v1/auth/refresh")
    relogin = post(IDENTITY + "/api/v1/auth/login", {"email": email, "password": PASSWORD}).json()
    assert relogin["accessToken"] and relogin["refreshToken"]


def test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile():
    wait_for_kafka()
    user_id = None
    kafka_stopped = False
    try:
        compose("stop", "kafka")
        kafka_stopped = True
        user_id = register_identity_account()
        initial = wait_for_outbox_retry_state(user_id, timeout=30)
        with db("profile") as connection, connection.cursor() as cur:
            cur.execute("select count(*) from user_profiles where user_id=%s", (user_id,))
            assert cur.fetchone()[0] == 0
        assert initial["topic"] == TOPIC
        assert initial["message_key"] == user_id
        original_event_id = initial["event_id"]
        compose("start", "kafka")
        kafka_stopped = False
        wait_for_kafka()
        record = consume_event(user_id, original_event_id)
        published = wait_for_outbox(user_id, "PUBLISHED")
        assert published["event_id"] == original_event_id
        assert record.topic == TOPIC
        assert record.key.decode() == user_id
        assert record.value["eventId"] == original_event_id
        assert record.value["eventType"] == "identity.user.created"
        assert record.value["payload"] == {"userId": user_id}
        assert wait_profile(user_id) is None
        with db("profile") as connection, connection.cursor() as cur:
            cur.execute("select count(*), min(full_name) from user_profiles where user_id=%s", (user_id,))
            profile_count, profile_name = cur.fetchone()
            assert (profile_count, profile_name) == (1, None)
        write_evidence(
            "kafka-outage-recovery.json",
            {
                "userId": user_id,
                "originalOutbox": initial,
                "publishedOutbox": published,
                "kafkaRecord": {"topic": record.topic, "key": record.key.decode(), "value": record.value},
                "profile": {"count": profile_count, "fullName": profile_name},
            },
        )
    finally:
        if kafka_stopped:
            compose("start", "kafka")
            wait_for_kafka()


def test_legacy_and_replay_are_idempotent_and_never_downgrade():
    p = producer()
    legacy_first_id = str(uuid.uuid4())
    legacy_first = envelope(legacy_first_id, "identity.user.provisioned", event_id=uuid.uuid4(), full_name="Legacy First")
    created_after_legacy = envelope(legacy_first_id, event_id=uuid.uuid4())
    for event in (legacy_first, created_after_legacy, legacy_first):
        p.send(TOPIC, key=legacy_first_id, value=event).get(timeout=10)
    p.flush()
    assert wait_profile(legacy_first_id, "Legacy First") == "Legacy First"

    created_first_id = str(uuid.uuid4())
    created = envelope(created_first_id, event_id=uuid.uuid4())
    legacy_after_created = envelope(created_first_id, "identity.user.provisioned", event_id=uuid.uuid4(), full_name="Legacy Second")
    for event in (created, created):
        p.send(TOPIC, key=created_first_id, value=event).get(timeout=10)
    p.flush()
    assert wait_profile(created_first_id) is None
    for event in (legacy_after_created, legacy_after_created):
        p.send(TOPIC, key=created_first_id, value=event).get(timeout=10)
    p.flush()
    assert wait_profile(created_first_id, "Legacy Second") == "Legacy Second"
    completed = envelope(created_first_id, "identity.user.provisioned", event_id=uuid.uuid4(), full_name="Should Not Overwrite")
    p.send(TOPIC, key=created_first_id, value=completed).get(timeout=10)
    p.send(TOPIC, key=created_first_id, value=created).get(timeout=10)
    p.flush()
    with db("profile") as connection, connection.cursor() as cur:
        cur.execute("select count(*), max(full_name) from user_profiles where user_id=%s", (legacy_first_id,))
        assert cur.fetchone() == (1, "Legacy First")
        cur.execute("select count(*), max(full_name) from user_profiles where user_id=%s", (created_first_id,))
        assert cur.fetchone() == (1, "Legacy Second")


def test_invalid_event_goes_to_real_dlt_without_profile_creation():
    user_id = str(uuid.uuid4())
    ensure_topic(DLT)
    consumer = KafkaConsumer(DLT, bootstrap_servers=KAFKA, auto_offset_reset="earliest", group_id=f"a04-dlt-{uuid.uuid4()}", consumer_timeout_ms=45000, value_deserializer=lambda v: json.loads(v))
    p = producer()
    p.send(TOPIC, key=user_id, value={"eventType": "identity.user.created", "eventVersion": 99, "payload": {"userId": user_id}}).get(timeout=10)
    p.flush()
    found = None
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline and found is None:
        try:
            for records in consumer.poll(timeout_ms=1000).values():
                for record in records:
                    if record.key.decode() == user_id:
                        found = record
                        break
                if found:
                    break
        except ValueError:
            time.sleep(0.2)
    consumer.close()
    assert found and found.key.decode() == user_id and found.value["eventVersion"] == 99
    with db("profile") as connection, connection.cursor() as cur:
        cur.execute("select count(*) from user_profiles where user_id=%s", (user_id,))
        assert cur.fetchone()[0] == 0


def test_profile_postgres_outage_recovery_retry_exhaustion_and_redrive():
    user_id = str(uuid.uuid4())
    event = envelope(user_id)
    ensure_topic(DLT)
    consumer = KafkaConsumer(DLT, bootstrap_servers=KAFKA, auto_offset_reset="earliest", group_id=f"a04-db-dlt-{uuid.uuid4()}", consumer_timeout_ms=70000, value_deserializer=lambda v: json.loads(v))
    compose("stop", "profile-postgres")
    try:
        p = producer()
        p.send(TOPIC, key=user_id, value=event).get(timeout=10)
        p.flush()
        found = None
        deadline = time.monotonic() + 70
        while time.monotonic() < deadline and found is None:
            try:
                for records in consumer.poll(timeout_ms=1000).values():
                    for record in records:
                        if record.key.decode() == user_id:
                            found = record
                            break
                    if found:
                        break
            except ValueError:
                time.sleep(0.2)
        assert found and found.key.decode() == user_id
        with pytest.raises(psycopg.Error):
            with db("profile") as connection:
                connection.execute("select 1")
    finally:
        consumer.close()
        compose("restart", "profile-postgres", timeout=90)
        wait_db(timeout=90)
        try:
            wait_for(PROFILE + "/actuator/health", timeout=30)
        except AssertionError:
            restart_profile_process()
    p = producer()
    p.send(TOPIC, key=user_id, value=event).get(timeout=10)
    p.flush()
    assert wait_profile(user_id) is None
    with db("profile") as connection, connection.cursor() as cur:
        cur.execute("select count(*) from user_profiles where user_id=%s", (user_id,))
        assert cur.fetchone()[0] == 1


def test_profile_jvm_restart_resumes_pending_event_once():
    user_id = str(uuid.uuid4())
    stop_profile_process()
    try:
        p = producer()
        p.send(TOPIC, key=user_id, value=envelope(user_id)).get(timeout=10)
        p.flush()
        with db("profile") as connection, connection.cursor() as cur:
            cur.execute("select count(*) from user_profiles where user_id=%s", (user_id,))
            assert cur.fetchone()[0] == 0
        restart_profile_process()
        assert wait_profile(user_id) is None
        with db("profile") as connection, connection.cursor() as cur:
            cur.execute("select count(*) from user_profiles where user_id=%s", (user_id,))
            assert cur.fetchone()[0] == 1
    finally:
        stop_restarted_profile()


def test_failed_identity_registration_has_no_downstream_profile():
    with db("identity") as identity_connection, identity_connection.cursor() as cur:
        cur.execute("select count(*) from platform_outbox_event")
        before_outbox = cur.fetchone()[0]
    with db("profile") as profile_connection, profile_connection.cursor() as cur:
        cur.execute("select count(*) from user_profiles")
        before_profiles = cur.fetchone()[0]
    response = requests.post(IDENTITY + "/api/v1/auth/register", json={"email": "not-an-email", "password": PASSWORD}, timeout=15)
    assert_http_status_range(response, 400, 500, "POST", IDENTITY + "/api/v1/auth/register")
    with db("identity") as identity_connection, identity_connection.cursor() as cur:
        cur.execute("select count(*) from platform_outbox_event")
        assert cur.fetchone()[0] == before_outbox
    with db("profile") as profile_connection, profile_connection.cursor() as cur:
        cur.execute("select count(*) from user_profiles")
        assert cur.fetchone()[0] == before_profiles


def test_security_boundaries_and_no_public_pending_profile():
    restarted_for_security = False
    try:
        try:
            wait_for(PROFILE + "/actuator/health", timeout=5)
        except AssertionError:
            restart_profile_process()
            restarted_for_security = True
        unauth = requests.get(PROFILE + "/api/v1/profiles/me", timeout=10)
        assert unauth.status_code == 401
        user_id = str(uuid.uuid4())
        p = producer()
        p.send(TOPIC, key=user_id, value=envelope(user_id)).get(timeout=10)
        p.flush()
        public = requests.get(PROFILE + f"/api/v1/tutors/{user_id}", timeout=10)
        assert public.status_code in (404, 403)
    finally:
        if restarted_for_security:
            stop_restarted_profile()
