// VER — Email verification and resend with real Identity + Mailpit, in fresh browser contexts.
import assert from 'node:assert/strict'
import { e2eTest, countApi } from '../helpers/harness.js'
import { createDriver, browser } from '../helpers/driver.js'
import { api, mailCount, registerAccount, waitForVerificationLink } from '../helpers/backend.js'
import { fillRegistration, submitRegistration, uiLoginSuccess } from '../helpers/flows.js'
import { pace, BUDGET } from '../helpers/pacer.js'
import { verify } from '../pages/locators.js'
import { emailFor, E2E_PASSWORD } from '../config.js'

const CONFIRM = '/api/v1/auth/verification/confirm'
const RESEND = '/api/v1/auth/verification/request'
const INVALID_TITLE = 'Invalid Verification Link'
const SERVER_COOLDOWN_MS = 61_000 // Identity: actionRecentlySent(userId, purpose, now - 60s)

// Unverified account for VER-006/VER-011, registered up front so the server-side
// per-account resend cooldown has (mostly) elapsed by the time VER-006 runs.
const resendEmail = emailFor('ver-006')
await registerAccount(resendEmail)
const resendRegisteredAt = Date.now()

async function resultTitle(b, expected) {
  const title = await b.el(verify.resultTitle)
  await b.driver.wait(async () => (await title.getText()) === expected, 15000, `expected "${expected}"`)
  return title.getText()
}

e2eTest('VER-001', 'Luồng đầy đủ: đăng ký → email → mở link ở browser MỚI → đăng nhập', 'Link mở trong Chrome profile mới (không state đăng ký) xác minh thành công với đúng 1 POST confirm 204; "Continue to Sign in" → đăng nhập → /.', async (b) => {
  const email = emailFor('ver-001')
  await fillRegistration(b, { email, password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: true })
  await b.waitPath('/verify', 15000)
  const mail = await waitForVerificationLink(email)
  const fresh = await createDriver()
  try {
    const f = browser(fresh)
    await pace('confirm')
    await f.driver.get(mail.url)
    const title = await resultTitle(f, 'Email verified successfully')
    assert.equal(await f.path(), '/verify-email', 'no redirect to /register (approved verification route)')
    assert.doesNotMatch(await f.text(), /simulated/i)
    const confirms = (await f.apiTraffic()).filter(r => r.path === CONFIRM)
    assert.deepEqual(confirms, [{ method: 'POST', path: CONFIRM, status: 204 }], 'single-use token sent exactly once (Strict Mode)')
    await f.click(verify.continueSignIn)
    await f.waitPath('/login')
    const session = await uiLoginSuccess(f, email)
    return { registration: '/verify', freshContextResult: title, confirmRequests: confirms, afterLogin: { route: await f.path(), session } }
  } finally {
    await fresh.quit()
  }
})

e2eTest('VER-002', 'Mở lại link đã dùng', 'Lần 1: thành công (204). Tải lại: 400 INVALID_TOKEN → "Invalid Verification Link" chung, có "Request a new verification email".', async b => {
  const email = emailFor('ver-002')
  await registerAccount(email)
  const mail = await waitForVerificationLink(email)
  await pace('confirm', 2)
  await b.driver.get(mail.url)
  const first = await resultTitle(b, 'Email verified successfully')
  await b.driver.navigate().refresh()
  const second = await resultTitle(b, INVALID_TITLE)
  const text = await b.text()
  assert.match(text, /invalid, incomplete, expired or has already been used/)
  await b.el(verify.requestNewLink)
  const confirms = (await b.apiTraffic()).filter(r => r.path === CONFIRM).map(r => r.status)
  assert.deepEqual(confirms, [204, 400])
  return { first, second, confirmStatuses: confirms }
})

e2eTest('VER-003', 'Thiếu token', 'Hiện trạng thái invalid ngay; không có POST confirm.', async b => {
  await b.go('/verify/result')
  const title = await resultTitle(b, INVALID_TITLE)
  assert.equal(countApi(await b.apiTraffic(), 'POST', CONFIRM), 0)
  return { title, confirmRequests: 0 }
})

e2eTest('VER-004', 'Token sai định dạng', '#token=abc → invalid ngay; không có POST confirm.', async b => {
  await b.go('/verify/result#token=abc')
  const title = await resultTitle(b, INVALID_TITLE)
  assert.equal(countApi(await b.apiTraffic(), 'POST', CONFIRM), 0)
  return { title, confirmRequests: 0 }
})

e2eTest('VER-005', 'Token đúng định dạng nhưng không tồn tại', '1 POST confirm → 400 INVALID_TOKEN; UI invalid chung (không suy diễn "expired").', async b => {
  await pace('confirm')
  await b.go(`/verify/result#token=${'Z'.repeat(43)}`)
  const title = await resultTitle(b, INVALID_TITLE)
  assert.doesNotMatch(await b.text(), /Verification Link Expired/)
  const confirms = (await b.apiTraffic()).filter(r => r.path === CONFIRM)
  assert.deepEqual(confirms, [{ method: 'POST', path: CONFIRM, status: 400 }])
  return { title, confirmRequests: confirms }
})

e2eTest('VER-006', 'Gửi lại link khi không còn state đăng ký', 'Từ link hỏng bấm "Request a new verification email" → /verify (không về /register), có ô email; resend → 202, thông báo không lộ tài khoản, nút cooldown; Mailpit nhận thêm 1 email.', async b => {
  const email = resendEmail
  await waitForVerificationLink(email)
  const wait = resendRegisteredAt + SERVER_COOLDOWN_MS - Date.now()
  if (wait > 0) await new Promise(r => setTimeout(r, wait)) // outside Identity's 60 s per-account cooldown
  const before = await mailCount(email)
  await b.go('/verify/result')
  await resultTitle(b, INVALID_TITLE)
  await b.click(verify.requestNewLink)
  await b.waitPath('/verify')
  await b.waitText('Enter your email address to receive a new verification link.')
  await b.type(verify.emailInput, email)
  await pace('resend')
  await b.click(verify.resend)
  await b.waitText('If this email belongs to an unverified account, a new verification email is on its way.')
  const button = await b.el(verify.resend)
  const cooldown = await button.getText()
  assert.match(cooldown, /^Resend Verification Email \(\d+s\)$/)
  assert.equal(await button.isEnabled(), false)
  const next = await waitForVerificationLink(email, { after: before })
  assert.equal(next.count, before + 1)
  assert.deepEqual((await b.apiTraffic()).filter(r => r.path === RESEND), [{ method: 'POST', path: RESEND, status: 202 }])
  return { route: await b.path(), cooldown, mailpitMessages: { before, after: next.count } }
})

e2eTest('VER-011', 'Cooldown resend phía server (60 s / tài khoản)', 'Resend lại ngay sau VER-006 (trong 60 s): Backend 202, UI cùng thông báo thành công, nhưng KHÔNG có email mới trong Mailpit.', async b => {
  const before = await mailCount(resendEmail)
  await b.go('/verify')
  await b.type(verify.emailInput, resendEmail)
  await pace('resend')
  await b.click(verify.resend)
  await b.waitText('If this email belongs to an unverified account, a new verification email is on its way.')
  await new Promise(r => setTimeout(r, 3000))
  const after = await mailCount(resendEmail)
  assert.equal(after, before, 'server suppressed the duplicate email')
  assert.deepEqual((await b.apiTraffic()).filter(r => r.path === RESEND), [{ method: 'POST', path: RESEND, status: 202 }])
  return { status: 202, mailpitMessages: { before, after } }
})

e2eTest('VER-007', 'Resend cho email không tồn tại', '202 và cùng thông báo thành công như email có thật (chống dò tài khoản); không có email nào được gửi.', async b => {
  const email = emailFor('ver-007-unknown')
  await b.go('/verify')
  await b.type(verify.emailInput, email)
  await pace('resend')
  await b.click(verify.resend)
  await b.waitText('If this email belongs to an unverified account, a new verification email is on its way.')
  await new Promise(r => setTimeout(r, 2000))
  assert.equal(await mailCount(email), 0)
  return { status: 202, mailpitMessages: 0 }
})

e2eTest('VER-008', 'Resend với email không hợp lệ', 'Lỗi phía client "Enter the email address you registered with."; không gọi API.', async b => {
  await b.go('/verify')
  await b.type(verify.emailInput, 'not-an-email')
  await b.click(verify.resend)
  await b.waitText('Enter the email address you registered with.')
  assert.equal(countApi(await b.apiTraffic(), 'POST', RESEND), 0)
  return { resendRequests: 0 }
})

e2eTest('VER-009', 'Mock authentication đã bị gỡ khỏi ứng dụng', 'Module auth-mock không còn tồn tại trong browser; không có Developer Demo Panel; ?scenario=success không giả lập thành công.', async b => {
  await b.go('/verify')
  const flag = await b.driver.executeAsyncScript(`const done = arguments[arguments.length - 1];
    import('/src/shared/config/authMocks.js').then(m => done('module:' + Object.keys(m).join(','))).catch(() => done('absent'))`)
  assert.equal(flag, 'absent', 'removed mock flag module cannot be imported')
  await b.go('/verify')
  await b.waitText('Resend Verification Email')
  assert.doesNotMatch(await b.text(), /Developer Demo Panel|Simulate/)
  await b.go('/verify/result?scenario=success')
  const title = await resultTitle(b, INVALID_TITLE)
  assert.doesNotMatch(await b.text(), /simulated/i)
  return { authMockModule: flag, scenarioLink: title }
})

e2eTest('VER-010', 'HTTP 429 khi resend quá nhiều', 'Sau khi vượt giới hạn mail của Identity: UI hiện "Too many attempts. Please wait N seconds" theo Retry-After và nút bị khóa đếm ngược.', async b => {
  // Exhaust the resend window on purpose (this is the behaviour under test).
  await pace('resend', BUDGET.resend)
  let limited = null
  for (let i = 0; i < 10 && !limited; i++) {
    const r = await api(RESEND, { email: emailFor('ver-010-burst') })
    if (r.status === 429) limited = r
  }
  assert.ok(limited, 'Identity returned 429 for the burst')
  await b.go('/verify')
  await b.type(verify.emailInput, emailFor('ver-010'))
  await b.click(verify.resend)
  await b.waitText('Too many attempts. Please wait')
  const text = await b.text()
  const seconds = Number(text.match(/Please wait (\d+) seconds/)?.[1])
  assert.ok(seconds > 0 && seconds <= 60, `Retry-After seconds shown (${seconds})`)
  const button = await b.el(verify.resend)
  assert.equal(await button.isEnabled(), false)
  assert.match(await button.getText(), /\(\d+s\)$/)
  const calls = (await b.apiTraffic()).filter(r => r.path === RESEND)
  assert.deepEqual(calls, [{ method: 'POST', path: RESEND, status: 429 }])
  return { apiRetryAfter: limited.retryAfter, uiSeconds: seconds, button: await button.getText() }
})

e2eTest('VER-012', 'Đăng ký → xác minh trong CÙNG tab không tạo preview session', 'Đăng ký thật → mở link xác minh trong cùng tab → thành công; không token, không key preview/demo trong storage; /, /learn/find-tutors, /become-a-tutor, /me đều chuyển về /login.', async b => {
  const email = emailFor('ver-012')
  await fillRegistration(b, { email, password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: true })
  await b.waitPath('/verify', 15000)
  const mail = await waitForVerificationLink(email)
  await pace('confirm')
  await b.driver.get(mail.url) // same tab, same storage as the registration
  await resultTitle(b, 'Email verified successfully')
  const storage = await b.driver.executeScript('return { session: Object.keys(sessionStorage), local: Object.keys(localStorage) }')
  assert.deepEqual(storage.session.filter(k => /ui-preview|mock/.test(k)), [], 'no preview/demo session state')
  assert.deepEqual(storage.local.filter(k => /token|mock/.test(k)), [], 'verification never creates a login session')
  const routes = {}
  for (const path of ['/', '/learn/find-tutors', '/become-a-tutor', '/me']) {
    await b.go(path)
    await b.waitPath('/login')
    routes[path] = await b.path()
  }
  assert.doesNotMatch(await b.text(), /Learner preview|Your Learner Dashboard/)
  return { verification: 'success', storage, routes }
})
