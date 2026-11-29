// RST — Forgot password and reset password against the real Identity, Mailpit and Vite proxy.
// Fresh Chrome profile per test. Reset links are read from the real email in Mailpit and opened
// exactly as a user would. Rate windows are paced; RST-016 deliberately exhausts the reset window.
import assert from 'node:assert/strict'
import { e2eTest, countApi } from '../helpers/harness.js'
import { createDriver, browser, WAIT_MS } from '../helpers/driver.js'
import { api, createVerifiedAccount, registerAccount, loginApi, mailCount, resetMailCount, waitForResetLink, waitForVerificationLink, requestResetApi } from '../helpers/backend.js'
import { uiLogin, uiLoginSuccess } from '../helpers/flows.js'
import { pace, recordUsage } from '../helpers/pacer.js'
import { forgot, reset, login, loginNotice, RESET_SUCCESS_NOTICE, FORGOT_SUCCESS_COPY } from '../pages/locators.js'
import { emailFor, E2E_PASSWORD, BASE_URL } from '../config.js'

const NEW_PASSWORD = 'TutorNET reset passphrase 2026!!'
const FAKE_TOKEN = 'A'.repeat(43)
const RESET_REQUEST = '/api/v1/auth/password/reset/request'
const RESET_CONFIRM = '/api/v1/auth/password/reset/confirm'
const REFRESH = '/api/v1/auth/token/refresh'
const CONFIRM_TITLE = 'can no longer be used'
const MISSING_TITLE = 'Open the link from your email'
const SETTLE_MS = 3000 // gives a mail worker time to deliver before asserting "no mail"

const sleep = ms => new Promise(r => setTimeout(r, ms))
const statusOf = (traffic, method, path) => traffic.filter(r => r.method === method && r.path === path).map(r => r.status)

async function openForgot(b) {
  await b.go('/forgot-password')
  await b.el(forgot.email)
}

async function submitForgot(b, email) {
  await b.type(forgot.email, email)
  await pace('reset')
  await b.click(forgot.submit)
}

async function openResetLink(b, url) {
  await b.driver.get(url)
  await b.el(reset.password)
}

async function fillReset(b, password, confirm = password, { unicode = false } = {}) {
  for (const [locator, value] of [[reset.password, password], [reset.confirm, confirm]]) {
    if (unicode) await b.setValue(locator, value)
    else await b.type(locator, value)
  }
}

// The invalid-state view re-renders once or twice after the heading appears; re-locate on stale.
async function retryStale(fn) {
  for (let attempt = 0; attempt < 5; attempt += 1) {
    try { return await fn() } catch (error) {
      if (!/stale element/i.test(String(error?.message))) throw error
      await sleep(300)
    }
  }
  return fn()
}

// Heading predicate for driver.wait: a stale node during a re-render is "not yet", not a failure.
async function headingIncludes(b, needle) {
  try { return (await headingText(b)).includes(needle) } catch (error) {
    if (/stale element/i.test(String(error?.message))) return false
    throw error
  }
}

async function headingText(b) {
  return (await b.el(reset.heading)).getText()
}

async function formPresent(b) {
  return (await b.driver.findElements(reset.password)).length > 0
}

e2eTest('RST-001', 'Quên mật khẩu với email đã xác minh: thông báo chung, một request 202, có email reset đúng cấu hình', 'Sau khi gửi: thông báo chung; POST reset/request 202; mail "reset your password" có link <5173>/reset-password#token=<43 ký tự>; nút khóa cooldown.', async b => {
  const account = await createVerifiedAccount(emailFor('rst-001'))
  const before = await resetMailCount(account.email)
  await openForgot(b)
  await submitForgot(b, account.email)
  const copy = await (await b.el(forgot.success)).getText()
  assert.equal(copy, FORGOT_SUCCESS_COPY, 'generic success copy')
  const traffic = await b.apiTraffic()
  assert.deepEqual(statusOf(traffic, 'POST', RESET_REQUEST), [202], 'one reset request, 202')
  const mail = await waitForResetLink(account.email, { after: before })
  assert.equal(mail.base, `${BASE_URL}/reset-password`, 'link points at the approved FE reset route')
  assert.equal(mail.token.length, 43)
  assert.equal(mail.subject, 'TutorNET: reset your password')
  const button = await b.el(forgot.submit)
  assert.equal(await button.isEnabled(), false, 'cooldown disables resend')
  assert.match(await button.getText(), /\(\d+s\)/)
  return { copy, traffic, link: mail.base, tokenLength: mail.token.length }
})

e2eTest('RST-002', 'Email không tồn tại: đúng thông báo và HTTP status như email thật, không có mail', 'Cùng thông báo chung với RST-001; POST 202; không có email reset nào được gửi.', async b => {
  const unknown = emailFor('rst-002-unknown')
  await openForgot(b)
  await submitForgot(b, unknown)
  const copy = await (await b.el(forgot.success)).getText()
  assert.equal(copy, FORGOT_SUCCESS_COPY, 'identical copy for an unknown email')
  const traffic = await b.apiTraffic()
  assert.deepEqual(statusOf(traffic, 'POST', RESET_REQUEST), [202], 'same 202 as a known email')
  await sleep(SETTLE_MS)
  assert.equal(await mailCount(unknown), 0, 'no mail for an unknown address')
  return { copy, status: 202, mails: 0 }
})

e2eTest('RST-003', 'Tài khoản chưa xác minh: nhận reset và reset xác minh email (quy tắc hiện tại của Identity)', 'Cùng thông báo chung; mail reset đến; sau reset, đăng nhập bằng mật khẩu mới thành công.', async b => {
  const email = emailFor('rst-003')
  await registerAccount(email)
  await openForgot(b)
  await submitForgot(b, email)
  assert.equal(await (await b.el(forgot.success)).getText(), FORGOT_SUCCESS_COPY)
  const mail = await waitForResetLink(email)
  await openResetLink(b, mail.url)
  await fillReset(b, NEW_PASSWORD)
  await pace('confirm')
  await b.click(reset.submit)
  await b.waitPath('/login', 15000)
  await uiLoginSuccess(b, email, NEW_PASSWORD)
  return { route: await b.path(), afterLogin: 'signed in with the new password' }
})

e2eTest('RST-004', 'Tài khoản đã vô hiệu hóa: cùng thông báo 202 và không gửi mail', 'Tài khoản tự vô hiệu hóa; forgot trả thông báo chung; không có email reset.', async b => {
  const account = await createVerifiedAccount(emailFor('rst-004'))
  const signIn = await loginApi(account.email)
  assert.equal(signIn.status, 200, 'fixture login')
  const disabled = await api('/api/v1/users/me/disable', { currentPassword: E2E_PASSWORD }, { headers: { Authorization: `Bearer ${signIn.data.accessToken}` } })
  assert.equal(disabled.status, 204, `self-disable ${disabled.status} ${disabled.data?.code ?? ''}`)
  await openForgot(b)
  await submitForgot(b, account.email)
  assert.equal(await (await b.el(forgot.success)).getText(), FORGOT_SUCCESS_COPY, 'same copy for a disabled account')
  assert.deepEqual(statusOf(await b.apiTraffic(), 'POST', RESET_REQUEST), [202])
  await sleep(SETTLE_MS)
  assert.equal(await resetMailCount(account.email), 0, 'no reset mail for a disabled account')
  return { copy: 'generic', status: 202, mails: 0 }
})

e2eTest('RST-005', 'Email trống hoặc sai định dạng: chặn ở client, không gọi API', 'Hiện lỗi "Enter a valid email address." dưới ô email; không có POST reset/request.', async b => {
  await openForgot(b)
  await b.type(forgot.email, 'not-an-email')
  await pace('reset')
  await b.click(forgot.submit)
  assert.equal(await (await b.el(forgot.inputError)).getText(), 'Enter a valid email address.')
  await b.type(forgot.email, '')
  await b.click(forgot.submit)
  assert.equal(await (await b.el(forgot.inputError)).getText(), 'Enter a valid email address.')
  assert.equal(countApi(await b.apiTraffic(), 'POST', RESET_REQUEST), 0, 'no request for invalid input')
  return { message: 'Enter a valid email address.', requests: 0 }
})

e2eTest('RST-006', 'Luồng đầy đủ: quên → mail → link (browser mới) → mật khẩu mới → login lại; mật khẩu cũ và refresh token cũ bị từ chối', 'Link mở đúng /reset-password, fragment bị xóa; sau reset chuyển /login kèm thông báo, không tự đăng nhập; mật khẩu cũ bị từ chối; mật khẩu mới đăng nhập được; refresh token cũ bị 401.', async b => {
  const account = await createVerifiedAccount(emailFor('rst-006'))
  const oldSession = await loginApi(account.email)
  assert.equal(oldSession.status, 200, 'fixture login before reset')
  const oldRefresh = oldSession.data.refreshToken
  const before = await resetMailCount(account.email)
  await openForgot(b)
  await submitForgot(b, account.email)
  const mail = await waitForResetLink(account.email, { after: before })
  const fresh = await createDriver()
  try {
    const f = browser(fresh)
    await openResetLink(f, mail.url)
    assert.equal(await f.path(), '/reset-password')
    assert.doesNotMatch(await f.url(), /#token|token=/, 'token removed from the address bar')
    await fillReset(f, NEW_PASSWORD)
    await pace('confirm')
    await f.click(reset.submit)
    await f.waitPath('/login', 15000)
    assert.equal(await (await f.el(loginNotice)).getText(), RESET_SUCCESS_NOTICE, 'success notice on login')
    assert.deepEqual((await f.session()).accessToken, 'absent', 'no automatic sign-in after reset')
    await uiLogin(f, account.email, E2E_PASSWORD)
    const oldError = await f.el(login.error)
    await f.driver.wait(async () => (await oldError.getText()).length > 0, WAIT_MS)
    assert.equal(await f.path(), '/login', 'old password refused')
    assert.equal((await f.session()).accessToken, 'absent')
    const session = await uiLoginSuccess(f, account.email, NEW_PASSWORD)
    const refreshed = await api(REFRESH, { refreshToken: oldRefresh })
    assert.equal(refreshed.status, 401, 'refresh token issued before the reset is revoked')
    const confirms = statusOf(await f.apiTraffic(), 'POST', RESET_CONFIRM)
    assert.deepEqual(confirms, [204], 'single confirm, 204')
    return { oldPassword: 'refused', newPassword: 'signed in', oldRefresh: refreshed.status, session, confirms }
  } finally {
    await fresh.quit()
  }
})

e2eTest('RST-007', 'Link đã dùng: mở lại và gửi lần 2 nhận INVALID_TOKEN, không hiện form lỗi chi tiết', 'Lần 1 (API) 204; mở lại link: form hiện, submit → 400 → trạng thái "can no longer be used" và liên kết xin link mới.', async b => {
  const account = await createVerifiedAccount(emailFor('rst-007'))
  const before = await resetMailCount(account.email)
  await requestResetApi(account.email)
  const mail = await waitForResetLink(account.email, { after: before })
  await pace('confirm')
  const first = await api(RESET_CONFIRM, { token: mail.token, password: NEW_PASSWORD })
  assert.equal(first.status, 204, 'first use succeeds (fixture)')
  await openResetLink(b, mail.url)
  await fillReset(b, 'Another passphrase 2026 ok')
  await pace('confirm')
  await b.click(reset.submit)
  await b.driver.wait(() => headingIncludes(b, CONFIRM_TITLE), WAIT_MS)
  const requestNewHref = await retryStale(async () => (await b.el(reset.requestNew)).getAttribute('href'))
  assert.equal(requestNewHref, `${BASE_URL}/forgot-password`)
  assert.deepEqual(statusOf(await b.apiTraffic(), 'POST', RESET_CONFIRM), [400], 'INVALID_TOKEN from the server')
  return { heading: await headingText(b), status: 400 }
})

e2eTest('RST-008', 'Thiếu fragment: không hiện form, không gọi API', 'Trang "Open the link from your email"; không có ô mật khẩu; không có POST confirm.', async b => {
  await b.go('/reset-password')
  await b.driver.wait(() => headingIncludes(b, MISSING_TITLE), WAIT_MS)
  assert.equal(await formPresent(b), false)
  assert.equal(countApi(await b.apiTraffic(), 'POST', RESET_CONFIRM), 0)
  return { heading: MISSING_TITLE, form: false }
})

e2eTest('RST-009', 'Fragment sai định dạng (42 ký tự, ký tự lạ): không hiện form, không gọi API', 'Cả hai trường hợp hiện trạng thái "Open the link"; không có POST confirm.', async b => {
  for (const hash of [`#token=${'A'.repeat(42)}`, '#token=short!']) {
    await b.go(`/reset-password${hash}`)
    await b.driver.wait(() => headingIncludes(b, MISSING_TITLE), WAIT_MS)
    assert.equal(await formPresent(b), false, `no form for ${hash}`)
  }
  assert.equal(countApi(await b.apiTraffic(), 'POST', RESET_CONFIRM), 0)
  return { cases: 2, requests: 0 }
})

e2eTest('RST-010', 'Token đúng 43 ký tự nhưng không tồn tại: API 400 INVALID_TOKEN → trạng thái invalid', 'Form hiện; submit mật khẩu hợp lệ → 400; hiện "can no longer be used".', async b => {
  await b.go(`/reset-password#token=${FAKE_TOKEN}`)
  await b.el(reset.password)
  await fillReset(b, NEW_PASSWORD)
  await pace('confirm')
  await b.click(reset.submit)
  await b.driver.wait(() => headingIncludes(b, CONFIRM_TITLE), WAIT_MS)
  assert.deepEqual(statusOf(await b.apiTraffic(), 'POST', RESET_CONFIRM), [400])
  return { heading: await headingText(b), status: 400 }
})

e2eTest('RST-011', 'Token xác minh email dùng để reset: bị từ chối đúng mục đích, và token xác minh vẫn còn dùng được', 'Reset với token verify → 400 INVALID_TOKEN; sau đó verify bằng chính token đó vẫn 204.', async b => {
  const email = emailFor('rst-011')
  await registerAccount(email)
  const verify = await waitForVerificationLink(email)
  await b.go(`/reset-password#token=${verify.token}`)
  await b.el(reset.password)
  await fillReset(b, NEW_PASSWORD)
  await pace('confirm')
  await b.click(reset.submit)
  await b.driver.wait(() => headingIncludes(b, CONFIRM_TITLE), WAIT_MS)
  assert.deepEqual(statusOf(await b.apiTraffic(), 'POST', RESET_CONFIRM), [400], 'wrong purpose refused')
  await pace('confirm')
  const verified = await api('/api/v1/auth/verification/confirm', { token: verify.token })
  assert.equal(verified.status, 204, 'the verification token was not consumed by the reset attempt')
  return { resetAttempt: 400, verifyAfter: 204 }
})

e2eTest('RST-013', 'Biên mật khẩu phía client (EP/BVA): 14 ký tự, 73 byte, không khớp xác nhận bị chặn, không gọi API', 'Mỗi trường hợp hiện lỗi đúng; không có POST confirm.', async b => {
  await b.go(`/reset-password#token=${FAKE_TOKEN}`)
  await b.el(reset.password)
  await fillReset(b, 'a'.repeat(14))
  await b.click(reset.submit)
  assert.equal(await (await b.el(reset.alert)).getText(), 'Password must contain at least 15 characters')
  await fillReset(b, 'a'.repeat(71) + 'é', 'a'.repeat(71) + 'é')
  await b.click(reset.submit)
  assert.match(await (await b.el(reset.alert)).getText(), /too long \(maximum 72 bytes/)
  await fillReset(b, 'a'.repeat(15), 'a'.repeat(16))
  await b.driver.wait(async () => (await (await b.el(reset.confirmError)).getText()) === 'Passwords do not match', WAIT_MS)
  await b.click(reset.submit)
  assert.equal(countApi(await b.apiTraffic(), 'POST', RESET_CONFIRM), 0, 'client rejects before any request')
  return { tooShort: 'rejected', tooLong: 'rejected', mismatch: 'rejected', requests: 0 }
})

e2eTest('RST-014', 'Biên hợp lệ: 15 ký tự tiếng Việt (NFC và NFD) được chấp nhận và gửi lên server', 'Server trả 400 INVALID_TOKEN (token giả), nghĩa là mật khẩu đã qua chính sách; cả NFC và NFD.', async b => {
  const nfc = 'Mật khẩu của em'
  const nfd = nfc.normalize('NFD')
  assert.equal([...nfc].length, 15, 'fixture has 15 code points')
  const outcomes = []
  for (const value of [nfc, nfd]) {
    // Leave the page first: re-navigating to the same URL only changes the fragment (no remount).
    await b.go('/login')
    await b.driver.get(`${BASE_URL}/reset-password#token=${FAKE_TOKEN}`)
    await b.el(reset.password)
    await fillReset(b, value, value, { unicode: true })
    await pace('confirm')
    await b.click(reset.submit)
    await b.driver.wait(() => headingIncludes(b, CONFIRM_TITLE), WAIT_MS)
    outcomes.push(statusOf(await b.apiTraffic(), 'POST', RESET_CONFIRM).at(-1))
  }
  assert.deepEqual(outcomes, [400, 400], 'server accepted the password and rejected only the fake token')
  return { nfc: 400, nfd: 400, codePoints: 15 }
})

e2eTest('RST-015', 'Chống submit đôi: hai lần bấm liên tiếp chỉ tạo đúng một request', 'Chỉ một POST reset/confirm dù bấm hai lần khi đang chờ.', async b => {
  await b.go(`/reset-password#token=${FAKE_TOKEN}`)
  await b.el(reset.password)
  await fillReset(b, NEW_PASSWORD)
  await pace('confirm')
  await b.latency(1500)
  // Both clicks run in one script on the live button, so no element reference can go stale.
  await b.driver.executeScript("const btn = document.querySelector('main form button[type=\"submit\"]'); btn.click(); btn.click();")
  await b.driver.wait(() => headingIncludes(b, CONFIRM_TITLE), 20000)
  await b.latency(0)
  const confirms = countApi(await b.apiTraffic(), 'POST', RESET_CONFIRM)
  assert.equal(confirms, 1, 'exactly one confirm request')
  return { confirmRequests: confirms }
})

e2eTest('RST-017', 'Cô lập phiên: reset tài khoản B không xóa phiên tài khoản A đang đăng nhập trên cùng trình duyệt', 'Phiên A còn nguyên (access token không đổi, không bị xóa) sau khi reset B; A vẫn vào được trang chủ.', async b => {
  const a = await createVerifiedAccount(emailFor('rst-017-a'))
  const other = await createVerifiedAccount(emailFor('rst-017-b'))
  await uiLoginSuccess(b, a.email)
  const beforeToken = await b.storage('access_token')
  const before = await resetMailCount(other.email)
  await requestResetApi(other.email)
  const mail = await waitForResetLink(other.email, { after: before })
  await openResetLink(b, mail.url)
  await fillReset(b, NEW_PASSWORD)
  await pace('confirm')
  await b.click(reset.submit)
  await b.waitPath('/login', 15000)
  // The access token may rotate on its own: the app refreshes after a 401 from /profiles/me
  // (local Profile does not accept Identity tokens, BE-009). What must not happen is a
  // logout or cleared session caused by the reset.
  assert.equal((await b.session()).accessToken, 'jwt', 'session A still has an access token')
  assert.match((await b.session()).refreshToken, /^present/, 'session A still has a refresh token')
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', '/api/v1/auth/logout'), 0, 'reset did not log session A out')
  await b.go('/')
  assert.equal(await b.path(), '/', 'account A still signed in')
  return { sessionA: 'kept', route: await b.path(), tokenRotatedByApp: beforeToken !== await b.storage('access_token') }
})

// Last on purpose: exhausts the Identity reset window for this IP (5/min). Nothing else in
// this file runs after it, and the pacer waits for a fresh window for later suites.
e2eTest('RST-016', 'Rate limit: 429 hiện thời gian chờ từ Retry-After và khóa nút gửi', 'Sau khi vượt 5 request/phút: thông báo "Please wait N seconds"; nút bị khóa với đếm ngược.', async b => {
  const account = await createVerifiedAccount(emailFor('rst-016'))
  // Start a window with enough time left so all six requests land in the same minute.
  const msLeft = 60000 - (Date.now() % 60000)
  if (msLeft < 25000) await sleep(msLeft + 200)
  // Reserve four through the pacer, then send the fifth directly; the UI submit is the sixth.
  await pace('reset', 4)
  const responses = []
  for (let i = 0; i < 5; i += 1) {
    const res = await api(RESET_REQUEST, { email: account.email })
    responses.push(res.status)
  }
  assert.deepEqual(responses, [202, 202, 202, 202, 202], 'five requests accepted in the window')
  recordUsage('reset', 1) // the fifth direct call; the UI submit below is the sixth
  await openForgot(b)
  await b.type(forgot.email, account.email)
  await b.click(forgot.submit)
  const alert = await b.el(forgot.alert)
  await b.driver.wait(async () => /Too many attempts\. Please wait \d+ seconds/.test(await alert.getText()), WAIT_MS)
  const button = await b.el(forgot.submit)
  assert.equal(await button.isEnabled(), false, 'button locked during Retry-After')
  const traffic = await b.apiTraffic()
  assert.equal(statusOf(traffic, 'POST', RESET_REQUEST).at(-1), 429)
  return { message: await alert.getText(), status: 429 }
})
