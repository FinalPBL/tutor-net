// REG — Registration against the real Identity Service and Mailpit (adapted from the
// mock-era REG-001..015, updated for the 15-code-point / 72-byte NFC password policy).
import assert from 'node:assert/strict'
import { e2eTest, countApi } from '../helpers/harness.js'
import { createVerifiedAccount, waitForVerificationLink } from '../helpers/backend.js'
import { fillRegistration, submitRegistration, validity } from '../helpers/flows.js'
import { register, verify } from '../pages/locators.js'
import { emailFor, E2E_PASSWORD, BASE_URL } from '../config.js'

const REGISTER = '/api/v1/auth/register'
const verifiedEmail = (await createVerifiedAccount(emailFor('reg-verified'))).email
const noSession = { accessToken: 'absent', refreshToken: 'absent', mockAccount: null }

async function clientRejected(b, message) {
  const alert = await b.el(register.alert)
  await b.driver.wait(async () => (await alert.getText()) === message, 10000, `expected alert "${message}"`)
  assert.equal(await b.path(), '/register')
  assert.equal(countApi(await b.apiTraffic(), 'POST', REGISTER), 0, 'client-side rejection must not call the API')
  assert.deepEqual(await b.session(), noSession)
  return { alert: await alert.getText(), route: await b.path(), registerCalls: 0 }
}

async function reachedCheckEmail(b, email) {
  await b.waitPath('/verify', 15000)
  assert.equal(await (await b.el(verify.checkEmailTitle)).getText(), 'Check your email')
  await b.waitText(email)
  assert.deepEqual(await b.session(), noSession, 'registration never creates a login session')
  const traffic = await b.apiTraffic()
  assert.deepEqual(traffic.filter(r => r.path === REGISTER), [{ method: 'POST', path: REGISTER, status: 201 }])
  const mail = await waitForVerificationLink(email)
  assert.equal(mail.base, new URL('/verify-email', BASE_URL).href, 'email links to the approved frontend verification route')
  return { route: await b.path(), registerResponse: 201, mailpit: { messages: mail.count, link: `${mail.base}#token=[REDACTED-TOKEN]` } }
}

e2eTest('REG-001', 'Email trống', 'Required email; focus email; giữ /register; không gọi API.', async b => {
  await fillRegistration(b, { email: '', password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: false })
  const v = await validity(b, register.email)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  assert.equal(countApi(await b.apiTraffic(), 'POST', REGISTER), 0)
  return { validity: v }
})

e2eTest('REG-002', 'Password trống', 'Required password; focus password; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-002'), password: '', confirm: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: false })
  const v = await validity(b, register.password)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  return { validity: v }
})

e2eTest('REG-003', 'Confirm password trống', 'Required confirmPassword; focus confirmPassword; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-003'), password: E2E_PASSWORD, confirm: '' })
  await submitRegistration(b, { callsApi: false })
  const v = await validity(b, register.confirm)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  return { validity: v }
})

e2eTest('REG-004', 'Email sai định dạng', 'typeMismatch trên email; giữ /register; không gọi API.', async b => {
  await fillRegistration(b, { email: 'not-an-email', password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: false })
  const v = await validity(b, register.email)
  assert.equal(v.typeMismatch, true)
  assert.equal(countApi(await b.apiTraffic(), 'POST', REGISTER), 0)
  return { validity: v }
})

e2eTest('REG-005', 'Password 14 ký tự (biên dưới −1)', '"Password must contain at least 15 characters"; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-005'), password: 'a'.repeat(14) })
  await submitRegistration(b, { callsApi: false })
  return clientRejected(b, 'Password must contain at least 15 characters')
})

e2eTest('REG-006', 'Password 15 ký tự (biên dưới)', 'Backend 201; đến /verify với đúng email; không tạo session; email thật trong Mailpit trỏ tới /verify/result.', async b => {
  const email = emailFor('reg-006')
  await fillRegistration(b, { email, password: 'a'.repeat(15) })
  await submitRegistration(b, { callsApi: true })
  return reachedCheckEmail(b, email)
})

e2eTest('REG-007', 'Password 14 emoji (UTF-16 length 28, 14 code points)', 'Chặn phía client theo code point: "at least 15 characters"; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-007'), password: '😀'.repeat(14), unicode: true })
  await submitRegistration(b, { callsApi: false })
  return clientRejected(b, 'Password must contain at least 15 characters')
})

e2eTest('REG-008', 'Confirm password không khớp', '"Passwords do not match"; giữ /register; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-008'), password: E2E_PASSWORD, confirm: E2E_PASSWORD + 'x' })
  await submitRegistration(b, { callsApi: false })
  return clientRejected(b, 'Passwords do not match')
})

e2eTest('REG-009', 'Chưa đồng ý điều khoản', '"Please accept the Terms of Service and Privacy Policy"; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-009'), password: E2E_PASSWORD, terms: false })
  await submitRegistration(b, { callsApi: false })
  return clientRejected(b, 'Please accept the Terms of Service and Privacy Policy')
})

e2eTest('REG-010', 'Idle → pending → verify', 'Pending: aria-busy=true, nút disabled "Creating account..."; sau đó /verify và email thật được gửi.', async b => {
  const email = emailFor('reg-010')
  await fillRegistration(b, { email, password: E2E_PASSWORD })
  await b.latency(1500)
  await submitRegistration(b, { callsApi: true })
  const button = await b.el(register.submit)
  await b.driver.wait(async () => (await button.getText()) === 'Creating account...', 3000)
  const form = await b.el(register.submit).then(() => b.driver.findElement({ css: 'form' }))
  const pending = { ariaBusy: await form.getAttribute('aria-busy'), enabled: await button.isEnabled(), text: await button.getText() }
  assert.deepEqual(pending, { ariaBusy: 'true', enabled: false, text: 'Creating account...' })
  await b.latency(0)
  return { pending, ...(await reachedCheckEmail(b, email)) }
})

e2eTest('REG-011', 'Chọn và bỏ điều khoản', 'Checkbox false → true → false; giữ /register.', async b => {
  await b.go('/register')
  const box = await b.el(register.terms)
  const states = [await box.isSelected()]
  await box.click(); states.push(await box.isSelected())
  await box.click(); states.push(await box.isSelected())
  assert.deepEqual(states, [false, true, false])
  return { states }
})

e2eTest('REG-012', 'Điều hướng Log in', 'Đến /login; form đăng nhập hiển thị; không còn khối mock credentials.', async b => {
  await b.go('/register')
  await b.click(register.logIn)
  await b.waitPath('/login')
  await b.waitText('Log in to TutorNET')
  assert.doesNotMatch(await b.text(), /Mock credentials|Demo@123456/)
  return { route: await b.path() }
})

e2eTest('REG-013', 'Điều hướng Terms of Service', 'Đến /terms; heading Terms of Service.', async b => {
  await b.go('/register')
  await b.click(register.termsLink)
  await b.waitPath('/terms'); await b.waitText('Terms of Service')
  return { route: await b.path() }
})

e2eTest('REG-014', 'Điều hướng Privacy Policy', 'Đến /privacy; heading Privacy Policy.', async b => {
  await b.go('/register')
  await b.click(register.privacyLink)
  await b.waitPath('/privacy'); await b.waitText('Privacy Policy')
  return { route: await b.path() }
})

e2eTest('REG-015', 'Đăng ký lại email CHƯA xác minh', 'Contract thật (reclaimUnverified): Backend 201, gửi email xác minh mới; UI đến /verify như đăng ký mới (không lộ tài khoản đã tồn tại).', async b => {
  const email = emailFor('reg-006') // created (unverified) by REG-006
  const before = (await waitForVerificationLink(email)).count
  await fillRegistration(b, { email, password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: true })
  await b.waitPath('/verify', 15000)
  assert.deepEqual((await b.apiTraffic()).filter(r => r.path === REGISTER), [{ method: 'POST', path: REGISTER, status: 201 }])
  const mail = await waitForVerificationLink(email, { after: before })
  return { route: await b.path(), registerStatus: 201, mailpitMessages: { before, after: mail.count } }
})

e2eTest('REG-020', 'Đăng ký email ĐÃ xác minh', 'Backend 409 EMAIL_EXISTS; UI hiện thông báo chung (không nói "already exists"); giữ /register; không session.', async b => {
  await fillRegistration(b, { email: verifiedEmail, password: E2E_PASSWORD })
  await submitRegistration(b, { callsApi: true })
  const alert = await b.el(register.alert)
  await b.driver.wait(async () => (await alert.getText()).length > 0, 10000)
  const message = await alert.getText()
  assert.equal(message, 'Unable to create an account with this email. Try signing in or use a different email.')
  assert.doesNotMatch(message, /already (exists|registered)/i)
  assert.equal(await b.path(), '/register')
  assert.deepEqual(await b.session(), noSession)
  assert.deepEqual((await b.apiTraffic()).filter(r => r.path === REGISTER), [{ method: 'POST', path: REGISTER, status: 409 }])
  return { message, route: await b.path(), registerStatus: 409 }
})

e2eTest('REG-016', 'Password 73 byte UTF-8 (biên trên +1)', 'Chặn phía client: "Password is too long..."; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-016'), password: 'a'.repeat(73) })
  await submitRegistration(b, { callsApi: false })
  return clientRejected(b, 'Password is too long (maximum 72 bytes; some characters use more than one byte)')
})

e2eTest('REG-017', 'NFC và whitespace-only', '"e"+U+0301 ×8 (16 code point thô, 8 sau NFC) bị chặn TOO_SHORT; 20 dấu cách bị chặn; không gọi API.', async b => {
  await fillRegistration(b, { email: emailFor('reg-017'), password: 'é'.repeat(8), unicode: true })
  await submitRegistration(b, { callsApi: false })
  const nfc = await clientRejected(b, 'Password must contain at least 15 characters')
  await fillRegistration(b, { email: emailFor('reg-017'), password: ' '.repeat(20) })
  await submitRegistration(b, { callsApi: false })
  const spaces = await clientRejected(b, 'Password must not be only spaces.')
  return { nfc: nfc.alert, whitespaceOnly: spaces.alert }
})

e2eTest('REG-018', 'Password 15 emoji (15 code point, 60 byte)', 'Client và Backend chấp nhận; đến /verify; email thật được gửi.', async b => {
  const email = emailFor('reg-018')
  await fillRegistration(b, { email, password: '😀'.repeat(15), unicode: true })
  await submitRegistration(b, { callsApi: true })
  return reachedCheckEmail(b, email)
})

e2eTest('REG-019', 'Không còn copy UI preview', 'Trang đăng ký không có "UI preview", "no account is created", "preview account".', async b => {
  await b.go('/register')
  await b.waitText('Create your TutorNET account')
  assert.doesNotMatch(await b.text(), /UI preview|no account is created|no email is sent|preview account/i)
  return { previewCopy: false }
})
