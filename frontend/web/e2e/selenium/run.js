// Runs the real-backend Selenium E2E suite: preflight → node:test (sequential) → results.
//   npm run test:e2e              (headless)
//   npm run test:e2e -- --headed
// Requires: Vite dev server on E2E_BASE_URL (mock authentication is removed from the app) and
// VITE_API_URL → Identity (dev proxy); Identity with IDENTITY_VERIFICATION_URL=<BASE>/verify/result;
// Mailpit HTTP API on E2E_MAILPIT_URL. 05-profile also needs Profile (+ Kafka provisioning and
// S3 storage) behind the same VITE_API_URL, e.g. the local edge (docs/integration/local-environment.md).
import { spawn, execFileSync } from 'node:child_process'
import { mkdir, writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { BASE_URL, MAILPIT_URL, webRoot } from './config.js'

const args = process.argv.slice(2)
const unknown = args.filter(a => !['--headed', '--headless'].includes(a) && !a.startsWith('--only='))
if (unknown.length) throw new Error(`Unknown option(s): ${unknown.join(' ')} (supported: --headed, --headless, --only=<file-substring>)`)
const stamp = new Date().toISOString().replace(/[-:]/g, '').replace(/\..+/, '').replace('T', '-')
const runId = `run${stamp}`
const runDir = resolve(webRoot, 'test-results/selenium-e2e', `RUN-${stamp}`)
await mkdir(runDir, { recursive: true })

async function preflight() {
  const checks = {}
  const app = await fetch(BASE_URL).catch(e => ({ ok: false, error: e.message }))
  checks.frontend = { url: BASE_URL, ok: app.ok === true }
  const probe = await fetch(new URL('/api/v1/auth/verification/confirm', BASE_URL), {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}',
  }).then(async r => ({ status: r.status, code: (await r.json().catch(() => ({}))).code }), e => ({ error: e.message }))
  // 400 VALIDATION_ERROR from Identity proves the Vite proxy reaches the real service.
  checks.identityViaProxy = { ...probe, ok: probe.status === 400 && probe.code === 'VALIDATION_ERROR' }
  const mailpit = await fetch(new URL('/api/v1/info', MAILPIT_URL)).catch(e => ({ ok: false, error: e.message }))
  checks.mailpit = { url: MAILPIT_URL, ok: mailpit.ok === true }
  // Mock authentication was removed: the former flag module must not be served as code and
  // the served Check Email screen must contain no demo panel.
  const [flagModule, checkEmail] = await Promise.all(['/src/shared/config/authMocks.js', '/src/features/auth-verify/ui/CheckEmail.jsx']
    .map(path => fetch(new URL(path, BASE_URL)).then(r => r.text()).catch(() => '')))
  checks.mockAuthRemoved = { ok: !/isAuthMockEnabled/.test(flagModule) && /requestVerification/.test(checkEmail) && !/Developer Demo Panel|mockResend/.test(checkEmail) }
  // Profile suite only: 401 UNAUTHORIZED without a token proves /api/v1/profiles reaches Profile.
  if (files.some(f => f.includes('05-profile'))) {
    const profile = await fetch(new URL('/api/v1/profiles/me', BASE_URL)).then(async r => ({ status: r.status, code: (await r.json().catch(() => ({}))).code }), e => ({ error: e.message }))
    checks.profileViaProxy = { ...profile, ok: profile.status === 401 }
  }
  // Marketplace suite only: 401 without a token proves the edge routes to Marketplace and Skill.
  if (files.some(f => f.includes('07-marketplace'))) {
    for (const [name, path] of [['marketplaceViaProxy', '/api/v1/opportunities'], ['skillViaProxy', '/api/v1/subjects']]) {
      const res = await fetch(new URL(path, BASE_URL)).then(async r => ({ status: r.status, code: (await r.json().catch(() => ({}))).code }), e => ({ error: e.message }))
      checks[name] = { ...res, ok: res.status === 401 }
    }
  }
  return checks
}

const only = args.find(a => a.startsWith('--only='))?.slice(7)
const files = ['01-login', '02-register', '03-verification', '04-session', '05-profile', '06-reset', '07-marketplace']
  .filter(f => !only || f.includes(only)).map(f => `./e2e/selenium/tests/${f}.e2e.js`)
const checks = await preflight()
let git = {}
try {
  git = { head: execFileSync('git', ['rev-parse', '--short', 'HEAD'], { cwd: webRoot }).toString().trim(),
    branch: execFileSync('git', ['branch', '--show-current'], { cwd: webRoot }).toString().trim() }
} catch { /* not a git checkout */ }
const environment = { runId, startedAt: new Date().toISOString(), baseUrl: BASE_URL, mailpitUrl: MAILPIT_URL, node: process.version, git, preflight: checks }
await writeFile(resolve(runDir, 'environment.json'), JSON.stringify(environment, null, 2))
console.log('Preflight:', JSON.stringify(checks))
if (!Object.values(checks).every(c => c.ok)) {
  console.error(`Preflight failed; no tests were run. See ${runDir}/environment.json`)
  process.exit(2)
}

const env = { ...process.env, E2E_RUN_DIR: runDir, E2E_RUN_ID: runId }
if (args.includes('--headed')) env.HEADLESS = 'false'
if (args.includes('--headless')) env.HEADLESS = 'true'
const child = spawn(process.execPath, ['--test', '--test-concurrency=1', '--test-reporter=./e2e/selenium/reporter.js', ...files],
  { cwd: webRoot, env, stdio: 'inherit' })
const code = await new Promise(r => child.once('exit', c => r(c ?? 1)))
console.log(`\nResults: ${runDir}/SUMMARY.md`)
process.exit(code)
