"""Exercise the real patch builder and rollout decisions against an in-memory Deployment."""
import io
import json
from pathlib import Path
import subprocess
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import guarded_rollout as rollout


NS = "tutornet-staging"
NAME = "scheduling-service"
REPO = "316658061951.dkr.ecr.ap-southeast-2.amazonaws.com/tutornet/aws-demo/scheduling"
OLD, NEW, OTHER = (REPO + "@sha256:" + c * 64 for c in "abc")
BASE = "/spec/template/spec/containers/1"


class GuardedRolloutTests(unittest.TestCase):
    def setUp(self):
        self.reset_deployment()

    def reset_deployment(self):
        self.meta = dict(uid="original", generation=7, namespace=NS, name=NAME)
        self.app = dict(name=NAME, image=OLD)
        self.containers = [dict(name="sidecar", image="unchanged"), self.app]
        self.spec = dict(replicas=2, template=dict(spec=dict(containers=self.containers)))
        self.doc = dict(kind="Deployment", metadata=self.meta, spec=self.spec)
        self.attempts = []
        self.before_patch = {}
        self.after_patch = {}
        self.before_read = {}
        self.read_timeouts = set()
        self.reads = 0
        self.now = 0
        self.log = io.StringIO()

    def ready(self):
        self.doc["status"] = dict(observedGeneration=self.meta["generation"], replicas=2,
                                  updatedReplicas=2, readyReplicas=2, availableReplicas=2)

    def fake_client(self, args, *, timeout, **kwargs):
        self.assertGreater(timeout, 0)
        self.assertLessEqual(timeout, 30)
        self.assertEqual(args[:4], ["kubectl", "--request-timeout=15s", "-n", NS])
        self.assertEqual(args[5:7], ["deployment", NAME])
        self.assertEqual(args[-2:], ["-o", "json"])
        if args[4] == "get":
            self.reads += 1
            if self.reads in self.before_read:
                self.before_read[self.reads]()
            if self.reads in self.read_timeouts:
                self.now += timeout
                raise subprocess.TimeoutExpired(args, timeout)
        else:
            self.assertEqual(args[4], "patch")
            self.assertEqual(args[7:9], ["--type=json", "-p"])
            ops = json.loads(args[9])
            self.attempts.append(ops)
            n = len(self.attempts)
            if n in self.before_patch:
                self.before_patch[n]()
            for op in ops[:-1]:
                self.assertEqual(op["op"], "test")
                value = self.doc
                for key in op["path"].split("/")[1:]:
                    value = value[int(key)] if isinstance(value, list) else value[key]
                if value != op["value"]:
                    raise subprocess.CalledProcessError(1, args)
            self.assertEqual(ops[-1]["op"], "replace")
            self.assertEqual(ops[-1]["path"], BASE + "/image")
            self.app["image"] = ops[-1]["value"]
            self.meta["generation"] += 1
            if n in self.after_patch:
                self.after_patch[n]()
        return subprocess.CompletedProcess(args, 0, json.dumps(self.doc))

    def execute(self):
        def sleep(seconds):
            self.now += seconds

        with patch.object(rollout.subprocess, "run", self.fake_client), \
                patch.object(rollout.time, "monotonic", lambda: self.now), \
                patch.object(rollout.time, "sleep", sleep):
            return rollout.deploy(NS, NAME, NAME, NEW, self.log)

    def test_success_waits_for_observed_generation_and_all_updated_replicas(self):
        self.ready()
        self.before_read[3] = lambda: self.doc["status"].update(observedGeneration=8, updatedReplicas=1)
        self.before_read[4] = self.ready
        self.assertEqual(self.execute(), 0)
        self.assertEqual(self.reads, 4)
        self.assertEqual(len(self.attempts), 1)
        self.assertIn("deployed_image=" + NEW, self.log.getvalue())
        self.assertIn("rollout_status=completed", self.log.getvalue())

    def test_no_op_zero_replicas_and_unsafe_previous_image_never_patch(self):
        for image, replicas in [(NEW, 2), (OLD, 0), ("other:latest", 2)]:
            with self.subTest(image=image, replicas=replicas):
                self.spec["replicas"] = replicas
                self.app["image"] = image
                self.assertNotEqual(self.execute(), 0)
                self.assertFalse(self.attempts)

    def test_drift_between_initial_read_and_patch_is_refused(self):
        self.before_patch[1] = lambda: self.app.update(image=OTHER)
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(self.app["image"], OTHER)
        self.assertEqual(len(self.attempts), 1)

    def test_lost_forward_response_does_not_arm_rollback(self):
        self.after_patch[1] = self.lose_response
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(len(self.attempts), 1)
        self.assertIn("update_status=unconfirmed", self.log.getvalue())
        self.assertIn("rollback_status=skipped", self.log.getvalue())

    @staticmethod
    def lose_response():
        raise subprocess.TimeoutExpired("patch", 30)

    def test_unexpected_patch_generation_never_arms_rollback(self):
        self.after_patch[1] = lambda: self.meta.update(generation=9)
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(len(self.attempts), 1)
        self.assertIn("update_status=unconfirmed", self.log.getvalue())

    def test_drift_while_waiting_does_not_start_rollback(self):
        self.before_read[2] = lambda: self.meta.update(generation=9)
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(len(self.attempts), 1)
        self.assertIn("rollback_status=skipped", self.log.getvalue())

    def test_independent_get_timeout_does_not_start_rollback(self):
        self.read_timeouts.add(2)
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(self.now, 30)
        self.assertEqual(self.app["image"], NEW)
        self.assertEqual(len(self.attempts), 1)
        self.assertIn("rollout_status=unverified", self.log.getvalue())
        self.assertIn("rollback_status=skipped", self.log.getvalue())

    def test_get_cut_short_by_rollout_deadline_allows_guarded_rollback(self):
        # The first rollout read completes with one second left after the poll sleep.
        self.before_read[2] = lambda: setattr(self, "now", rollout.ROLLOUT_SECONDS - 6)
        self.read_timeouts.add(3)
        self.after_patch[2] = self.ready
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(self.now, rollout.ROLLOUT_SECONDS)
        self.assertIn("rollout_status=timeout", self.log.getvalue())
        self.assertEqual(len(self.attempts), 2)
        self.assertEqual(self.attempts[1], [
            {"op": "test", "path": "/metadata/uid", "value": "original"},
            {"op": "test", "path": "/metadata/generation", "value": 8},
            {"op": "test", "path": "/spec/replicas", "value": 2},
            {"op": "test", "path": BASE + "/name", "value": NAME},
            {"op": "test", "path": BASE + "/image", "value": NEW},
            {"op": "replace", "path": BASE + "/image", "value": OLD},
        ])
        self.assertEqual(self.app["image"], OLD)
        self.assertIn("rollback_status=completed", self.log.getvalue())

    def test_replacement_during_reverse_rollout_is_not_reported_as_restored(self):
        self.doc["status"] = dict(observedGeneration=8, conditions=[
            dict(type="Progressing", status="False", reason="ProgressDeadlineExceeded")
        ])
        self.after_patch[2] = self.ready
        self.before_read[3] = lambda: self.meta.update(uid="replacement")
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(len(self.attempts), 2)
        self.assertIn("rollout_status=deadline_exceeded", self.log.getvalue())
        self.assertIn("rollback_status=drift", self.log.getvalue())
        self.assertNotIn("rollback_image=", self.log.getvalue())

    def test_timeout_restores_only_original_image_and_still_fails_job(self):
        self.after_patch[2] = self.ready
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(self.now, 180)
        self.assertEqual(self.app["image"], OLD)
        self.assertEqual(len(self.attempts), 2)
        for ops, generation, image in zip(self.attempts, (7, 8), (OLD, NEW)):
            self.assertEqual({op["path"]: op["value"] for op in ops[:-1]}, {
                "/metadata/uid": "original", "/metadata/generation": generation,
                "/spec/replicas": 2, BASE + "/name": NAME, BASE + "/image": image,
            })
        self.assertIn("rollback_status=completed", self.log.getvalue())
        self.assertIn("rollback_image=" + OLD, self.log.getvalue())
        self.assertNotIn("rollout_status=completed", self.log.getvalue())

    def test_intervening_actor_at_rollback_cannot_be_overwritten(self):
        for field, value in (("generation", 9), ("uid", "replacement"), ("replicas", 0),
                             ("name", "different"), ("image", OTHER)):
            with self.subTest(field=field):
                self.reset_deployment()
                target = {"generation": self.meta, "uid": self.meta, "replicas": self.spec,
                          "name": self.app, "image": self.app}[field]
                self.before_patch[2] = lambda: target.update({field: value})
                self.assertNotEqual(self.execute(), 0)
                self.assertEqual(len(self.attempts), 2)
                self.assertEqual(target[field], value)
                self.assertNotEqual(self.app["image"], OLD)
                self.assertIn("rollback_status=unconfirmed", self.log.getvalue())

    def test_ambiguous_rollback_is_never_retried_or_reported_as_restored(self):
        self.after_patch[2] = self.lose_response
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(len(self.attempts), 2)
        self.assertIn("rollback_status=unconfirmed", self.log.getvalue())
        self.assertNotIn("rollback_image=", self.log.getvalue())

    def test_rollback_must_be_ready_before_deadline(self):
        self.assertNotEqual(self.execute(), 0)
        self.assertEqual(self.now, 360)
        self.assertEqual(len(self.attempts), 2)
        self.assertIn("rollback_status=timeout", self.log.getvalue())
        self.assertNotIn("rollback_status=completed", self.log.getvalue())
