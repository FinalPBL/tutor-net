// Real Backend fixtures: calls go through the same Vite proxy the browser uses, and
// verification tokens come from the real email in Mailpit. Nothing is mocked.
import { BASE_URL, MAILPIT_URL, E2E_PASSWORD } from '../config.js'
import { pace } from './pacer.js'

const sleep = ms => new Promise(r => setTimeout(r, ms))
export const TOKEN_IN_LINK = /[#?&]token=([A-Za-z0-9_-]+)/

export async function api(path, body, { method = 'POST', headers = {} } = {}) {
  const res = await fetch(new URL(path, BASE_URL), {
    method, headers: { 'Content-Type': 'application/json', ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await res.text()
  let data
  try { data = text ? JSON.parse(text) : null } catch { data = text }
  return { status: res.status, data, retryAfter: res.headers.get('retry-after') }
}

async function mailpitSearch(email) {
  const res = await fetch(new URL('/api/v1/messages', MAILPIT_URL))
  if (!res.ok) throw new Error(`Mailpit search failed: ${res.status}`)
  const messages = (await res.json()).messages ?? []
  const needle = email.toLowerCase()
  return messages.filter(message => JSON.stringify(message).toLowerCase().includes(needle))
}

export async function mailCount(email) {
  return (await mailpitSearch(email)).length
}

// Waits for the newest verification email (optionally: more than `after` messages).
// 30 s matches the Identity smoke script (mail worker polls every 5 s; SMTP is async).
export async function waitForVerificationLink(email, { after = 0, timeoutMs = 30_000 } = {}) {
  const deadline = Date.now() + timeoutMs
  while (Date.now() < deadline) {
    const messages = await mailpitSearch(email)
    if (messages.length > after) {
      const res = await fetch(new URL(`/api/v1/message/${messages[0].ID}`, MAILPIT_URL))
      const message = await res.json()
      const body = [message.Text, message.HTML].filter(Boolean).join('\n')
      const match = body.match(TOKEN_IN_LINK)
      if (match) {
        const base = new URL('/verify-email', BASE_URL).href
        return { url: `${base}#token=${match[1]}`, base, token: match[1], count: messages.length, subject: message.Subject }
      }
    }
    await sleep(400)
  }
  throw new Error(`No verification email within ${timeoutMs} ms`)
}

async function withRateRetry(call) {
  for (let attempt = 0; attempt < 3; attempt++) {
    const result = await call()
    if (result.status !== 429) return result
    await sleep(((Number(result.retryAfter) || 30) + 1) * 1000)
  }
  throw new Error('Fixture call kept hitting the Identity rate limit')
}

export async function registerAccount(email, password = E2E_PASSWORD) {
  const result = await withRateRetry(async () => { await pace('register'); return api('/api/v1/auth/register', { email, password }) })
  if (result.status !== 201) throw new Error(`Fixture register failed: ${result.status} ${result.data?.code}`)
  return result.data
}

export async function createVerifiedAccount(email, password = E2E_PASSWORD) {
  await registerAccount(email, password)
  const { token } = await waitForVerificationLink(email)
  const result = await withRateRetry(async () => { await pace('confirm'); return api('/api/v1/auth/verification/confirm', { token }) })
  if (result.status !== 204) throw new Error(`Fixture verification failed: ${result.status} ${result.data?.code}`)
  return { email, password }
}

export async function loginApi(email, password = E2E_PASSWORD) {
  await pace('login')
  return api('/api/v1/auth/login', { email, password })
}

const RESET_SUBJECT = /reset your password/i

export async function resetMailCount(email) {
  return (await mailpitSearch(email)).filter(m => RESET_SUBJECT.test(m.Subject)).length
}

// Waits for the newest password-reset email (more than `after` reset mails) and returns the
// link exactly as delivered: `<reset-url>#token=<token>`.
export async function waitForResetLink(email, { after = 0, timeoutMs = 30_000 } = {}) {
  const deadline = Date.now() + timeoutMs
  while (Date.now() < deadline) {
    const messages = (await mailpitSearch(email)).filter(m => RESET_SUBJECT.test(m.Subject))
    if (messages.length > after) {
      const message = await (await fetch(new URL(`/api/v1/message/${messages[0].ID}`, MAILPIT_URL))).json()
      const match = message.Text?.match(TOKEN_IN_LINK)
      if (match) return { url: `${match[1]}#token=${match[2]}`, base: match[1], token: match[2], count: messages.length, subject: message.Subject }
    }
    await sleep(400)
  }
  throw new Error(`No password reset email for ${email} within ${timeoutMs} ms`)
}

// Fixture: a verified account, then a reset request paced through the reset bucket.
export async function requestResetApi(email) {
  return withRateRetry(async () => { await pace('reset'); return api('/api/v1/auth/password/reset/request', { email }) })
}
