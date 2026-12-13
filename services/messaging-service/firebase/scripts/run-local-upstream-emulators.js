import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { assertSafeLocalUpstreamFixture } from './local-upstream-emulator-guard.js';

export async function launchLocalUpstreamEmulators() {
  assertSafeLocalUpstreamFixture();
}

async function main() {
  try {
    process.exitCode = await launchLocalUpstreamEmulators();
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    console.error(`Local E10 emulator runner: ${message}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  void main();
}
