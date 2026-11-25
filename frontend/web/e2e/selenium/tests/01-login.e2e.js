// FR01 — Login against the real Identity Service (adapted from the mock-era FR01-001..015).
import assert from 'node:assert/strict'
import { e2eTest, countApi } from '../helpers/harness.js'
import { createVerifiedAccount, registerAccount } from '../helpers/backend.js'
import { uiLogin, uiLoginSuccess, validity } from '../helpers/flows.js'
import { login, header, DEMO_IDENTITY, GENERIC_LOGIN_ERROR } from '../pages/locators.js'
import { emailFor, E2E_PASSWORD } from '../config.js'
import { pace } from '../helpers/pacer.js'

const verified = await createVerifiedAccount(emailFor('login-verified'))
const unverifiedEmail = emailFor('login-unverified')
await registerAccount(unverifiedEmail)

const LOGIN = '/api/v1/auth/login'
const REFRESH = '/api/v1/auth/token/refresh'

async function genericFailure(b) {
  const error = await b.el(login.error)
  await b.driver.wait(async () => (await error.getText()) === GENERIC_LOGIN_ERROR, 10000)
  assert.equal(await b.path(), '/login')
  assert.deepEqual(await b.session(), { accessToken: 'absent', refreshToken: 'absent', mockAccount: null })
  assert.equal(await (await b.el(login.submit)).isEnabled(), true)
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', REFRESH), 0, 'a failed login must not trigger refresh')
  return { message: await error.getText(), route: await b.path(), session: await b.session(), traffic }
}

e2eTest('FR01-001', 'Email để trống', 'Chrome báo required, focus identifier; ở /login; không gọi API; không token.', async b => {
  await b.type(login.password, E2E_PASSWORD)
  await b.click(login.submit)
  const v = await validity(b, login.identifier)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  assert.equal(countApi(await b.apiTraffic(), 'POST', LOGIN), 0)
  return { validity: v, route: await b.path(), session: await b.session() }
})

e2eTest('FR01-002', 'Password để trống', 'Required password, focus password; ở /login; không gọi API.', async b => {
  await b.type(login.identifier, verified.email)
  await b.click(login.submit)
  const v = await validity(b, login.password)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  assert.equal(countApi(await b.apiTraffic(), 'POST', LOGIN), 0)
  return { validity: v, route: await b.path() }
})

e2eTest('FR01-003', 'Cả hai trường trống', 'Required, focus identifier; ở /login; không gọi API.', async b => {
  await b.click(login.submit)
  const v = await validity(b, login.identifier)
  assert.equal(v.valueMissing, true); assert.equal(v.focused, true)
  assert.equal((await b.apiTraffic()).length, 0)
  return { validity: v, route: await b.path() }
})

e2eTest('FR01-004', 'Đăng nhập bằng email đã xác minh', 'Đến /; access token là JWT thật, có refresh token, không có mock account; đúng 1 POST /auth/login 200.', async b => {
  const session = await uiLoginSuccess(b, verified.email)
  const traffic = await b.apiTraffic()
  assert.deepEqual(traffic.filter(r => r.path === LOGIN), [{ method: 'POST', path: LOGIN, status: 200 }])
  return { route: await b.path(), session, traffic }
})

e2eTest('FR01-005', 'Đăng nhập bằng phím Enter', 'Enter trong ô password gửi form; đến /; JWT thật.', async b => {
  await b.type(login.identifier, verified.email)
  await b.type(login.password, E2E_PASSWORD)
  await pace('login')
  await (await b.el(login.password)).sendKeys('\n')
  await b.driver.wait(async () => (await b.path()) === '/', 15000)
  const session = await b.session()
  assert.equal(session.accessToken, 'jwt')
  return { route: await b.path(), session }
}, { timeout: 180_000 })

e2eTest('FR01-006', 'Sai mật khẩu', 'Thông báo chung (không phân biệt lý do); ở /login; không token; không gọi refresh; nút Log in enabled.', async b => {
  await uiLogin(b, verified.email, 'definitely the wrong password')
  return genericFailure(b)
})

e2eTest('FR01-007', 'Identifier không tồn tại', 'Cùng thông báo với sai mật khẩu (chống dò tài khoản); ở /login; không token.', async b => {
  await uiLogin(b, emailFor('does-not-exist'), E2E_PASSWORD)
  return genericFailure(b)
})

e2eTest('FR01-008', 'Tài khoản chưa xác minh email', 'Backend trả AUTHENTICATION_FAILED; UI hiện cùng thông báo chung; không token.', async b => {
  await uiLogin(b, unverifiedEmail, E2E_PASSWORD)
  return genericFailure(b)
})

e2eTest('FR01-009', 'Thử lại sau lỗi', 'Lần đầu sai → lỗi chung; sửa mật khẩu trong cùng form → đăng nhập thành công.', async b => {
  await uiLogin(b, verified.email, 'wrong password first try')
  const failure = await genericFailure(b)
  await b.type(login.password, E2E_PASSWORD)
  await pace('login')
  await b.click(login.submit)
  await b.driver.wait(async () => (await b.path()) === '/', 15000)
  return { failure: failure.message, success: { route: await b.path(), session: await b.session() } }
})

e2eTest('FR01-010', 'Trạng thái pending', 'Khi request đang chạy: nút disabled và "Logging in..."; sau lỗi nút trở lại "Log in" enabled.', async b => {
  // Latency only after the page (and its Vite modules) has loaded.
  await b.type(login.identifier, verified.email)
  await b.type(login.password, 'wrong password while slow')
  await b.latency(1500)
  await pace('login')
  await b.click(login.submit)
  const button = await b.el(login.submit)
  await b.driver.wait(async () => (await button.getText()) === 'Logging in...', 3000)
  const pending = { enabled: await button.isEnabled(), text: await button.getText() }
  assert.deepEqual(pending, { enabled: false, text: 'Logging in...' })
  await b.driver.wait(async () => (await button.getText()) === 'Log in', 15000)
  assert.equal(await button.isEnabled(), true)
  return { pending, after: { enabled: true, text: 'Log in' } }
})

e2eTest('FR01-011', 'Hiện/ẩn mật khẩu', 'type password → text → password; giá trị giữ nguyên.', async b => {
  await b.type(login.password, 'visible check value')
  const field = await b.el(login.password)
  const types = [await field.getAttribute('type')]
  await b.click(login.showPassword); types.push(await field.getAttribute('type'))
  await b.click(login.hidePassword); types.push(await field.getAttribute('type'))
  assert.deepEqual(types, ['password', 'text', 'password'])
  assert.equal(await field.getAttribute('value'), 'visible check value')
  return { types }
})

e2eTest('FR01-012', 'Điều hướng Sign up', 'Đến /register; form đăng ký hiển thị.', async b => {
  await b.click(login.signUp)
  await b.waitPath('/register')
  await b.waitText('Create your TutorNET account')
  return { route: await b.path() }
})

e2eTest('FR01-013', 'Forgot password', 'Đến /forgot-password; heading Forgot password; không token.', async b => {
  await b.click(login.forgot)
  await b.waitPath('/forgot-password')
  await b.waitText('Forgot password')
  return { route: await b.path(), session: await b.session() }
})

e2eTest('FR01-014', 'Email có khoảng trắng đầu/cuối', 'Identifier được trim trước khi gửi; đăng nhập thành công.', async b => {
  const session = await uiLoginSuccess(b, `  ${verified.email}  `)
  return { route: await b.path(), session }
})

e2eTest('FR01-015', 'Tài khoản thật không nhận demo identity/quyền', 'Sau login: không có tên/email demo; menu Me không lộ demo identity; /find-requests (Tutor) chuyển về /my-requests; /my-requests (Learner) truy cập được.', async b => {
  await uiLoginSuccess(b, verified.email)
  await b.waitText('Me')
  const home = await b.text()
  assert.doesNotMatch(home, DEMO_IDENTITY)
  await b.click(header.me)
  const menu = await b.text()
  assert.doesNotMatch(menu, DEMO_IDENTITY)
  await b.go('/find-requests')
  await b.waitPath('/my-requests')
  return { homeHasDemoIdentity: false, menuHasDemoIdentity: false, menuText: menu.split('\n').filter(l => /Demo Mode|member|Profile|Log out/i.test(l)), tutorRouteRedirect: await b.path() }
})
