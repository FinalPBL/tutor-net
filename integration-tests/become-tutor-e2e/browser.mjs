import assert from 'node:assert/strict'
import { spawn, execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { mkdtemp, readFile, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'

const gateway = 'http://127.0.0.1:48589'
const web = 'http://127.0.0.1:45174'
const mail = 'http://127.0.0.1:48025'
const nonce = randomUUID().slice(0, 8)
const password = 'TutorNET-' + randomUUID()

async function wait(label, test, timeout = 90000) {
  const end = Date.now() + timeout
  let lastError
  while (Date.now() < end) {
    try {
      const result = await test()
      if (result) return result
    } catch (error) {
      lastError = error
    }
    await delay(450)
  }
  throw new Error('Timed out: ' + label, { cause: lastError })
}

async function request(path, options = {}, rateRetries = 5) {
  const { origin = gateway, method = 'GET', body, token, status } = options
  const response = await fetch(origin + path, {
    method, body: body === undefined ? undefined : JSON.stringify(body),
    headers: {
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    signal: AbortSignal.timeout(40000),
  })
  const raw = await response.text()
  if (status ? response.status !== status : !response.ok) {
    let code
    try { code = JSON.parse(raw).code } catch { /* response may be HTML */ }
    // Gateway rejects before forwarding when its rate limiter is still warming up.
    if (code === 'RATE_LIMIT_UNAVAILABLE' && rateRetries > 0) {
      await delay(1000)
      return request(path, options, rateRetries - 1)
    }
    throw new Error(method + ' ' + path + ' returned ' + response.status + ' ' + (code ?? ''))
  }
  return raw ? JSON.parse(raw) : null
}

async function register(label) {
  const email = label + '-' + nonce + '@example.test'
  const { userId } = await request('/api/v1/auth/register', { method: 'POST', body: { email, password } })
  assert.match(userId, /^[a-f0-9-]{36}$/i)
  const verification = await wait('Mailpit verification for ' + label, async () => {
    const inbox = await request('/api/v1/messages', { origin: mail })
    const item = inbox.messages.find(message => message.To?.some(address => address.Address === email))
    if (!item) return null
    const message = await request('/api/v1/message/' + item.ID, { origin: mail })
    return (message.Text + ' ' + message.HTML).match(/[#?&]token=([A-Za-z0-9_-]+)/)?.[1]
  })
  await request('/api/v1/auth/verification/confirm', { method: 'POST', body: { token: verification } })
  return { email, userId }
}

await wait('Gateway, Identity, Profile and Web ready', async () => {
  const ready = await Promise.all([
    gateway + '/actuator/health/readiness', 'http://127.0.0.1:48080/actuator/health',
    'http://127.0.0.1:48083/actuator/health', web,
  ].map(url => fetch(url, { signal: AbortSignal.timeout(8000) }).then(r => r.ok)))
  return ready.every(Boolean)
}, 300000)
const learner = await register('tutor-applicant')
const admin = await register('tutor-review-admin')
execFileSync('docker', ['exec', 'tutornet-identity-become-tutor-identity-postgres-1', 'psql', '-v', 'ON_ERROR_STOP=1',
  '-U', 'identity_e2e', '-d', 'identity_e2e', '-c',
  "INSERT INTO user_roles (user_id,role_id,granted_at) SELECT '" + admin.userId +
  "',id,now() FROM roles WHERE code='ADMIN' ON CONFLICT DO NOTHING"], { stdio: 'pipe' })
const { accessToken: adminToken } = await request('/api/v1/auth/login', {
  method: 'POST', body: { email: admin.email, password },
})

const work = await mkdtemp(join(tmpdir(), 'tutornet-become-tutor-edge-'))
const certificate = join(work, 'certificate.png')
await writeFile(certificate, Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+mnfcAAAAASUVORK5CYII=', 'base64',
))
const edge = spawn(process.env.EDGE_BIN || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', [
  '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
  '--remote-debugging-port=0', '--remote-debugging-address=127.0.0.1',
  '--user-data-dir=' + work, 'about:blank',
], { stdio: 'ignore', windowsHide: true })
let socket
try {
  const endpoint = await wait('Edge DevTools', async () => {
    const [port] = (await readFile(join(work, 'DevToolsActivePort'), 'utf8')).split(/\r?\n/)
    return (await fetch('http://127.0.0.1:' + port + '/json/version').then(r => r.json())).webSocketDebuggerUrl
  })
  socket = new WebSocket(endpoint)
  await new Promise((resolve, reject) => {
    socket.addEventListener('open', resolve, { once: true })
    socket.addEventListener('error', reject, { once: true })
  })
  const pending = new Map()
  let call = 0
  let loginUnavailable = 0
  socket.addEventListener('message', event => {
    const value = JSON.parse(event.data)
    const response = value.method === 'Network.responseReceived' ? value.params.response : null
    if (response?.status === 503 && response.url.endsWith('/api/v1/auth/login')) loginUnavailable++
    const entry = pending.get(value.id)
    if (!entry) return
    pending.delete(value.id)
    if (value.error) entry.reject(new Error(value.error.message))
    else entry.resolve(value.result)
  })
  const send = (method, params = {}, sessionId) => new Promise((resolve, reject) => {
    const id = ++call
    pending.set(id, { resolve, reject })
    socket.send(JSON.stringify({ id, method, params, sessionId }))
  })
  const { targetId } = await send('Target.createTarget', { url: 'about:blank' })
  const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true })
  const cmd = (method, params) => send(method, params, sessionId)
  await cmd('Network.enable')
  const run = async (fn, ...args) => {
    const result = await cmd('Runtime.evaluate', {
      expression: '(' + fn.toString() + ')(...' + JSON.stringify(args) + ')',
      awaitPromise: true, returnByValue: true,
    })
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.text)
    return result.result.value
  }
  const go = path => cmd('Page.navigate', { url: web + path })
  const see = text => wait('screen shows ' + text, () => run(value => document.body.innerText.includes(value), text))
  const input = (selector, value) => wait('input ' + selector, () => run((key, text) => {
    const field = document.querySelector(key)
    if (!field) return false
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(field), 'value').set.call(field, text)
    field.dispatchEvent(new Event(field.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }))
    return true
  }, selector, value))
  const click = text => wait('button ' + text, () => run(label => {
    const button = [...document.querySelectorAll('button')].find(item => !item.disabled && item.textContent.trim() === label)
    if (!button) return false
    button.click()
    return true
  }, text))
  const browserTokens = () => run(() => ({
    access: localStorage.getItem('access_token'), refresh: localStorage.getItem('refresh_token'),
  }))
  const roles = token => JSON.parse(Buffer.from(token.split('.')[1], 'base64url')).roles

  await go('/login')
  await input('#identifier', learner.email)
  await input('#password', password)
  const submitLogin = () => wait('sign-in form submits', () => run(() => {
    const button = document.querySelector('form button[type=submit]')
    if (!button || button.disabled) return false
    button.click()
    return true
  }))
  await submitLogin()
  let retried = 0
  const initial = await wait('Learner session', async () => {
    const tokens = await browserTokens()
    if (tokens.access) return tokens
    if (loginUnavailable > retried && retried < 5) {
      retried++
      await submitLogin()
    }
    return null
  })
  assert.deepEqual(roles(initial.access), ['LEARNER'])
  await wait('Learner Profile provisioned by Kafka', () => request('/api/v1/profiles/me', { token: initial.access }))
  await go('/become-a-tutor')
  await see('Become a Tutor')
  await input('input[name=fullName]', 'Application learner ' + nonce)
  await input('input[name=years]', '2')
  await input('select[name=mode]', 'ONLINE')
  await wait('certificate picker', async () => {
    const { root } = await cmd('DOM.getDocument')
    const { nodeId } = await cmd('DOM.querySelector', { nodeId: root.nodeId, selector: 'input[type=file]' })
    if (!nodeId) return false
    await cmd('DOM.setFileInputFiles', { nodeId, files: [certificate] })
    return true
  })
  await input('input[name=certificateName]', 'Teaching certificate')
  await click('Save draft')
  await see('Draft saved.')
  const draft = await request('/api/v1/profiles/me', { token: initial.access })
  assert.equal(draft.tutor.verificationStatus, 'DRAFT')
  assert.equal(draft.tutor.certificates[0].certificateName, 'Teaching certificate')
  await request('/api/v1/tutors/' + learner.userId, { status: 404, token: adminToken })
  assert.equal((await request('/api/v1/admin/profiles?status=PENDING', { token: adminToken })).items
    .some(item => item.userId === learner.userId), false)
  await go('/become-a-tutor')
  await see('Teaching certificate')
  await click('Submit for review')
  await see('Application submitted')
  const decisions = '/api/v1/admin/tutors/' + learner.userId + '/verification'
  await request(decisions, { method: 'POST', body: { status: 'VERIFIED' }, token: initial.access, status: 403 })
  await request(decisions, { method: 'POST', body: { status: 'REJECTED' }, token: adminToken })
  await see('Application Rejected')
  assert.deepEqual((await request('/api/v1/users/me', { token: initial.access })).roles, ['LEARNER'])
  await input('input[name=years]', '3')
  await click('Resubmit for review')
  await see('Application submitted')
  await request(decisions, { method: 'POST', body: { status: 'VERIFIED' }, token: adminToken })
  await see('Tutor Application Approved')
  await wait('Identity applied Kafka decision', async () => {
    const account = await request('/api/v1/users/me', { token: initial.access })
    return account.roles.includes('TUTOR') && account.roles.includes('LEARNER')
  })
  assert.deepEqual(roles((await browserTokens()).access), ['LEARNER'])
  await click('Switch to Tutor mode')
  await see('Active mode: Tutor')
  const activated = await browserTokens()
  assert.notEqual(activated.refresh, initial.refresh)
  assert.deepEqual(new Set(roles(activated.access)), new Set(['LEARNER', 'TUTOR']))
  const publicTutor = await request('/api/v1/tutors/' + learner.userId, { token: activated.access })
  assert.equal(publicTutor.tutor.experienceYears, 3)
  console.log('PASS: Web draft + MinIO certificate, rejection, resubmission, Admin approval, real Kafka role grant, token refresh and Tutor mode.')
} finally {
  socket?.close()
  edge.kill()
}
