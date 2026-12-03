import { resolve, dirname } from 'node:path'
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

// A token shaped like a JWT that can never verify (its signature is the word "invalid"), built at
// run time so no token-like literal sits in the source. Used to simulate an ended session.
export const unusableJwt = (payload = { sub: 'x' }, header = { alg: 'RS256' }) =>
  `${[header, payload].map(part => Buffer.from(JSON.stringify(part)).toString('base64url')).join('.')}.invalid`

export const emailFor = tag => `e2e-${RUN_ID}-${tag}@example.test`.toLowerCase()

for (const url of [BASE_URL, MAILPIT_URL]) {
  if (!['localhost', '127.0.0.1', '[::1]'].includes(new URL(url).hostname)) {
    throw new Error(`E2E targets must be local; refusing ${url}`)
  }
}
