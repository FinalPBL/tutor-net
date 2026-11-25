// SES — Session lifecycle in a real browser with the real Axios client/interceptor and the
// real Identity Service. Protected UI pages are still mock-data pages, so token-refresh
// scenarios drive the app's own API client module (served by Vite) via executeAsyncScript.
import assert from 'node:assert/strict'
import { e2eTest, countApi } from '../helpers/harness.js'
import { api, createVerifiedAccount } from '../helpers/backend.js'
import { uiLogin, uiLoginSuccess } from '../helpers/flows.js'
import { header, login, GENERIC_LOGIN_ERROR, DEMO_IDENTITY } from '../pages/locators.js'
import { emailFor } from '../config.js'

const account = await createVerifiedAccount(emailFor('session'))
const REFRESH = '/api/v1/auth/token/refresh'
const ME = '/api/v1/auth/me'

// Runs `body` (async JS, may use `client` = shared/api, `session` = sessionApi) in the page.
function inPage(b, body, ...args) {
  return b.driver.executeAsyncScript(`
    const done = arguments[arguments.length - 1];
    const args = Array.prototype.slice.call(arguments, 0, -1);
    Promise.all([import('/src/shared/api/index.js'), import('/src/entities/session/api/sessionApi.js')])
      .then(([client, session]) => (async () => { ${body} })())
      .then(done, e => done({ error: String(e && e.stack || e) }));`, ...args)
}

e2eTest('SES-001', 'Khôi phục session sau reload', 'Sau login và reload: vẫn ở /, JWT còn; route protected (/messaging) truy cập được.', async b => {
  await uiLoginSuccess(b, account.email)
  await b.driver.navigate().refresh()
  await b.waitText('Me')
  assert.equal(await b.path(), '/')
  assert.equal((await b.session()).accessToken, 'jwt')
  await b.go('/messaging')
  await new Promise(r => setTimeout(r, 800))
  assert.equal(await b.path(), '/messaging')
  return { afterReload: '/', protectedRoute: await b.path(), session: await b.session() }
})

e2eTest('SES-002', 'Đăng xuất qua UI và thu hồi phía server', 'Me → Log out: về /login, token local bị xóa; POST /auth/logout 204; refresh token cũ bị server từ chối (401); route protected chuyển về /login.', async b => {
  await uiLoginSuccess(b, account.email)
  const oldRefresh = await b.storage('refresh_token')
  await b.click(header.me)
  await b.click(header.logout)
  await b.waitPath('/login')
  await b.driver.wait(async () => countApi(await b.apiTraffic(), 'POST', '/api/v1/auth/logout') === 1, 10000)
  assert.deepEqual(await b.session(), { accessToken: 'absent', refreshToken: 'absent', mockAccount: null })
  // Wait for the actual HTTP response of the logout request (not just the request), then assert.
  let logoutCall
  await b.driver.wait(async () => {
    logoutCall = (await b.apiTraffic()).find(r => r.path === '/api/v1/auth/logout' && r.status !== null)
    return Boolean(logoutCall)
  }, 10000, 'no HTTP response for POST /auth/logout')
  assert.equal(logoutCall.status, 204)
  const reuse = await api(REFRESH, { refreshToken: oldRefresh })
  assert.equal(reuse.status, 401, 'revoked refresh token is rejected by Identity')
  await b.go('/messaging')
  await b.waitPath('/login')
  return { logoutStatus: logoutCall.status, revokedRefreshReuse: reuse.status, protectedRoute: await b.path() }
})

e2eTest('SES-003', 'Nhiều request 401 đồng thời → 1 refresh', 'Access token hỏng: 2 request /auth/me song song → đúng 1 POST /auth/token/refresh 200, cả hai retry thành công 200, token được rotate.', async b => {
  await uiLoginSuccess(b, account.email)
  const before = await b.storage('refresh_token')
  await b.driver.executeScript("localStorage.setItem('access_token', 'expired-or-invalid-access-token')")
  const result = await inPage(b, `
    const [a, c] = await Promise.all([client.api.get('/api/v1/auth/me'), client.api.get('/api/v1/auth/me')]);
    return { statuses: [a.status, c.status], sameUser: a.data.userId === c.data.userId };`)
  assert.equal(result.error, undefined, result.error)
  assert.deepEqual(result.statuses, [200, 200])
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', REFRESH), 1, 'single-flight refresh')
  assert.equal(countApi(traffic, 'POST', '/api/v1/auth/refresh'), 0, 'legacy path not used')
  assert.deepEqual(traffic.filter(r => r.path === ME).map(r => r.status).sort(), [200, 200, 401, 401])
  assert.equal((await b.session()).accessToken, 'jwt')
  assert.notEqual(await b.storage('refresh_token'), before, 'refresh token rotated')
  return { ...result, refreshCalls: 1, meStatuses: traffic.filter(r => r.path === ME).map(r => r.status) }
})

e2eTest('SES-004', 'Đăng xuất khi refresh đang chạy', 'Refresh đang bay khi logout(): token KHÔNG được ghi lại sau khi refresh trả về; request gốc bị từ chối; không redirect cưỡng bức; logout trả về { serverRevoked }.', async b => {
  await uiLoginSuccess(b, account.email)
  await b.driver.executeScript("localStorage.setItem('access_token', 'expired-or-invalid-access-token')")
  await b.latency(1200)
  const result = await inPage(b, `
    const pending = client.api.get('/api/v1/auth/me').then(r => 'resolved:' + r.status, e => 'rejected');
    // /me 401 arrives after ~1.2s, then the refresh starts; log out while it is in flight.
    await new Promise(r => setTimeout(r, 1800));
    const loggedOut = await session.logout();
    const outcome = await pending;
    await new Promise(r => setTimeout(r, 1500));
    return { outcome, loggedOut, access: localStorage.getItem('access_token'), refresh: localStorage.getItem('refresh_token'), path: location.pathname };`)
  await b.latency(0)
  assert.equal(result.error, undefined, result.error)
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', REFRESH), 1, 'a refresh was in flight during logout')
  assert.equal(result.access, null, 'no session resurrection (access)')
  assert.equal(result.refresh, null, 'no session resurrection (refresh)')
  assert.equal(result.outcome, 'rejected')
  assert.equal(result.path, '/', 'stale refresh does not force a redirect')
  assert.equal(typeof result.loggedOut.serverRevoked, 'boolean')
  return { outcome: result.outcome, logout: result.loggedOut, tokensAfter: { access: 'absent', refresh: 'absent' }, refreshCalls: 1 }
})

e2eTest('SES-005', 'Sai mật khẩu khi đang có session cũ', 'Có refresh token cũ trong storage, login sai → lỗi chung; KHÔNG gọi /auth/token/refresh; ở /login.', async b => {
  await uiLoginSuccess(b, account.email)
  const before = await b.session()
  await uiLogin(b, account.email, 'wrong password with stale session')
  const error = await b.el(login.error)
  await b.driver.wait(async () => (await error.getText()) === GENERIC_LOGIN_ERROR, 10000)
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', REFRESH), 0)
  assert.equal(await b.path(), '/login')
  return { before, message: await error.getText(), refreshCalls: 0, loginStatuses: traffic.filter(r => r.path === '/api/v1/auth/login').map(r => r.status) }
})

e2eTest('SES-006', 'Refresh token không hợp lệ → kết thúc session', 'Access hỏng + refresh không hợp lệ: refresh 401 → xóa token và chuyển tới /login đúng một lần.', async b => {
  await uiLoginSuccess(b, account.email)
  await b.driver.executeScript("localStorage.setItem('access_token', 'expired'); localStorage.setItem('refresh_token', 'A'.repeat(43))")
  await b.driver.executeScript(`import('/src/shared/api/index.js').then(c => c.api.get('/api/v1/auth/me')).catch(() => {})`)
  await b.waitPath('/login', 15000)
  assert.deepEqual(await b.session(), { accessToken: 'absent', refreshToken: 'absent', mockAccount: null })
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', REFRESH), 1)
  return { route: await b.path(), refreshStatus: traffic.find(r => r.path === REFRESH)?.status }
})

e2eTest('SES-007', 'Route riêng tư khi chưa login và danh tính thật sau login', 'Khách: mọi route riêng tư → /login. Sau login thật: menu Me không có "Demo Mode", không có Tutor Mode; /become-a-tutor mở được (không bị đẩy về /register).', async b => {
  const guest = {}
  for (const path of ['/', '/me', '/learn/find-tutors', '/learn/create-request', '/learn/complete-profile', '/become-a-tutor', '/messaging', '/my-requests']) {
    await b.go(path)
    await b.waitPath('/login')
    guest[path] = await b.path()
  }
  await uiLoginSuccess(b, account.email)
  await b.click(header.me)
  const menu = await b.el(header.menu)
  const menuText = await menu.getText()
  assert.doesNotMatch(menuText, /Demo Mode|sample learner profile|Tutor Mode/)
  assert.match(menuText, /Become a Tutor/)
  await b.go('/become-a-tutor')
  await b.waitText('Apply to Become a Tutor')
  assert.equal(await b.path(), '/become-a-tutor')
  assert.doesNotMatch(await b.text(), DEMO_IDENTITY)
  return { guest, menu: menuText.split('\n'), becomeTutor: await b.path() }
})
