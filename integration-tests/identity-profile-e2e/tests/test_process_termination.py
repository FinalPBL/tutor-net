import subprocess
from unittest.mock import patch

import pytest

import test_e2e


class FakeStream:
    def __init__(self):
        self.closed = False

    def close(self):
        self.closed = True


class FakeProcess:
    def __init__(self, exited=False, timeout_once=False):
        self.stdout = FakeStream()
        self.stderr = FakeStream()
        self.pid = 1234
        self.terminated = False
        self.killed = False
        self._exited = exited
        self._timeout_once = timeout_once

    def poll(self):
        return 0 if self._exited else None

    def terminate(self):
        self.terminated = True

    def kill(self):
        self.killed = True
        self._exited = True

    def wait(self, timeout=None):
        if self._timeout_once:
            self._timeout_once = False
            raise subprocess.TimeoutExpired("fake", timeout)
        self._exited = True
        return 0


def test_windows_termination_command_selection():
    with patch.object(test_e2e, "_is_windows", return_value=True):
        assert test_e2e._termination_command(42) == ["taskkill", "/PID", "42", "/T", "/F"]


def test_linux_sigterm_selection():
    with patch.object(test_e2e, "_is_windows", return_value=False):
        assert test_e2e._termination_command(42) == ["kill", "-TERM", "42"]


def test_owned_process_escalates_to_sigkill_after_timeout():
    process = FakeProcess(timeout_once=True)
    test_e2e.terminate_owned_process(process, timeout=1)
    assert process.terminated
    assert process.killed
    assert process.stdout.closed and process.stderr.closed


def test_already_exited_process_is_reaped_and_handles_closed():
    process = FakeProcess(exited=True)
    test_e2e.terminate_owned_process(process, timeout=1)
    assert not process.terminated
    assert not process.killed
    assert process.stdout.closed and process.stderr.closed


def test_external_termination_rejects_unrelated_pid():
    with patch.object(test_e2e, "_process_command_line", return_value="java -jar other-service.jar"), patch.object(test_e2e.os, "kill") as kill:
        with pytest.raises(test_e2e.ProcessTerminationError, match="expected Profile JVM"):
            test_e2e.terminate_external_profile(42, "profile-service.jar")
        kill.assert_not_called()


def test_external_termination_handles_already_exited_pid():
    with patch.object(test_e2e, "_process_command_line", side_effect=test_e2e.ProcessTerminationError("PID 42 is no longer present")):
        test_e2e.terminate_external_profile(42, "profile-service.jar")
