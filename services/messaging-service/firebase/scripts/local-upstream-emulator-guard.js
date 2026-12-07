const blocker = 'BLOCKED: no harness-owned Messaging process fixture verifies demo-tutornet, loopback Firestore, non-live credentials, and no external Firestore egress; no Firebase emulator or mutating HTTP was started';

export function assertSafeLocalUpstreamFixture() {
  throw new Error(blocker);
}
