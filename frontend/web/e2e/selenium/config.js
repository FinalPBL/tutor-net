import { resolve, dirname } from 'node:path'
import { readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

export const webRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')

// Vite dev server (auth mocks OFF) that proxies /api to the real Identity Service.
export const BASE_URL = process.env.E2E_BASE_URL || 'http://localhost:5173'
// Mailpit HTTP API used to read real verification emails.
export const MAILPIT_URL = process.env.E2E_MAILPIT_URL || 'http://localhost:58025'
export const HEADLESS = !['0', 'false'].includes(String(process.env.HEADLESS ?? 'true').toLowerCase())

// Set by run.js; a standalone `node --test` run writes to a "manual" folder.
export const RUN_DIR = process.env.E2E_RUN_DIR || resolve(webRoot, 'test-results/selenium-e2e/manual')
export const RUN_ID = process.env.E2E_RUN_ID || `manual-${Date.now()}`

// Local test-only credential for throwaway @example.test accounts (not a secret).
// Valid under Identity PasswordPolicy: 30 code points, ASCII.
export const E2E_PASSWORD = 'TutorNET e2e passphrase 2026!!'
export const PROTECTED_INPUT = process.env.E2E_PROTECTED_INPUT || ''

// The protected fixture is supplied outside the repository by the local runtime owner.
// Read it only in-process; never place its values in arguments, logs, or evidence.
export async function readProtectedAccount() {
  if (!PROTECTED_INPUT) throw new Error('Protected E2E input is not configured')
  try {
    const parsed = JSON.parse(await readFile(PROTECTED_INPUT, 'utf8'))
    const account = parsed.account ?? parsed
    if (typeof account.email !== 'string' || typeof account.password !== 'string' || !account.email || !account.password) {
      throw new Error('invalid protected account shape')
    }
    return { email: account.email, password: account.password }
  } catch {
    throw new Error('Protected E2E input could not be loaded')
  }
}

export const emailFor = tag => `e2e-${RUN_ID}-${tag}@example.test`.toLowerCase()

for (const url of [BASE_URL, MAILPIT_URL]) {
  if (!['localhost', '127.0.0.1', '[::1]'].includes(new URL(url).hostname)) {
    throw new Error(`E2E targets must be local; refusing ${url}`)
  }
}
