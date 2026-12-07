import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import { assertSafeLocalUpstreamFixture } from './local-upstream-emulator-guard.js';
import { launchLocalUpstreamEmulators } from './run-local-upstream-emulators.js';

const blocked = /BLOCKED: no harness-owned Messaging process fixture verifies demo-tutornet, loopback Firestore, non-live credentials, and no external Firestore egress/;

test('fixture gate blocks when no safe owned Messaging process exists', () => {
  assert.throws(() => assertSafeLocalUpstreamFixture(), blocked);
});

test('launcher blocks before probes or emulator start despite environment and health declarations', async () => {
  const operations = [];
  await assert.rejects(
    launchLocalUpstreamEmulators({
      env: {
        TUTORNET_LOCAL_E2E: 'true',
        TUTORNET_LOCAL_E2E_LEASE: 'granted',
        FIREBASE_ENABLED: 'true',
        FIREBASE_PROJECT_ID: 'demo-tutornet',
        FIRESTORE_EMULATOR_HOST: '127.0.0.1:8085',
        MESSAGING_PROCESS_HEALTHY: 'true',
        MESSAGING_PROCESS_PID: '1234',
      },
      isPortAvailable: async () => { operations.push('port probe'); return true; },
      verifyMessagingProcess: async () => {
        operations.push('claimed verification');
        return true;
      },
      executeFirebase: async () => { operations.push('Firebase start'); return 0; },
    }),
    blocked,
  );
  assert.deepEqual(operations, []);
});

test('opted-in E10 flow invokes the fixture gate before its first mutating request', async () => {
  const source = await readFile(new URL('../local-upstream.e2e.test.js', import.meta.url), 'utf8');
  const testStart = source.indexOf("test('real local Messaging upstream flow'");
  const guard = source.indexOf('assertSafeLocalUpstreamFixture();', testStart);
  const firstMutation = source.indexOf('const openResponse = await fetch(', testStart);
  assert.ok(testStart >= 0 && guard > testStart && firstMutation > guard);
});
