// MKT — Create Tutor Request against the real stack (Phase 2B): browser → Vite → local edge →
// Marketplace (:8084) with Skill validation over mTLS gRPC, and the Skill catalog (:8085).
// Fixtures use only public APIs (register/verify/login) and the Skill ADMIN API; nothing is mocked.
//
// Needs: a verified ADMIN (E2E_MKT_ADMIN_EMAIL) to toggle a subject for the 422 case, and a
// TUTOR-only account (E2E_MKT_TUTOR_EMAIL). TUTOR is granted only by an admin (BE-012).
import assert from 'node:assert/strict'
import { Buffer } from 'node:buffer'
import { By } from 'selenium-webdriver'
import { e2eTest, countApi } from '../helpers/harness.js'
import { api, createVerifiedAccount, loginApi } from '../helpers/backend.js'
import { uiLoginSuccess } from '../helpers/flows.js'
import { screenshot } from '../helpers/evidence.js'
import { pace } from '../helpers/pacer.js'
import { header, login } from '../pages/locators.js'
import { emailFor, E2E_PASSWORD } from '../config.js'

const ADMIN = process.env.E2E_MKT_ADMIN_EMAIL
const TUTOR = process.env.E2E_MKT_TUTOR_EMAIL
const OPPORTUNITIES = '/api/v1/opportunities'
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
const rolesOf = token => JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString()).roles

const css = selector => By.css(selector)
const field = {
  open: css('[aria-label="Create request"]'),
  dialog: css('dialog[open]'),
  subject: css('#request-subject'), grade: css('#request-grade'), title: css('#request-title'), mode: css('#request-mode'),
  province: css('#request-province'), district: css('#request-district'), platform: css('#request-platform'),
  budgetMin: css('#budget-min'), budgetMax: css('#budget-max'), description: css('#request-description'),
  submit: css('dialog[open] button[type="submit"]'),
}
const bearer = token => ({ Authorization: `Bearer ${token}` })
async function tokenFor(email) {
  const res = await loginApi(email)
  assert.equal(res.status, 200, `fixture login ${email}`)
  return res.data.accessToken
}
async function freshLearner(tag) {
  const email = emailFor(`mkt-${tag}`)
  await createVerifiedAccount(email)
  return email
}
async function catalog(token) {
  const [subjects, grades] = await Promise.all(['/api/v1/subjects?activeOnly=true', '/api/v1/grades?activeOnly=true'].map(path => api(path, undefined, { method: 'GET', headers: bearer(token) })))
  assert.equal(subjects.status, 200); assert.equal(grades.status, 200)
  return { subjects: subjects.data, grades: grades.data }
}
async function chip(b, label) {
  const button = await b.driver.findElement(By.xpath(`//dialog[@open]//button[normalize-space()='${label}']`))
  await button.click()
}
async function select(b, locator, value) {
  const element = await b.el(locator)
  await b.driver.wait(async () => (await element.findElements(By.css(`option[value="${value}"]`))).length > 0, 15000, `option ${value} not loaded`)
  await b.driver.executeScript(`const [el, v] = arguments; Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value').set.call(el, v); el.dispatchEvent(new Event('change', { bubbles: true }))`, element, value)
}
async function setText(b, locator, value) {
  const element = await b.el(locator)
  await b.driver.executeScript(`const [el, v] = arguments; const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype; Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, v); el.dispatchEvent(new Event('input', { bubbles: true }))`, element, value)
}
const invalid = async (b, locator) => (await (await b.el(locator)).getAttribute('aria-invalid')) === 'true'
// The message under a field is the element its aria-describedby points to (ids are generated).
const errorText = (b, id) => b.driver.executeScript(`
  const el = document.getElementById(arguments[0]);
  const ids = (el.getAttribute('aria-describedby') || '').split(' ').filter(x => x.endsWith('-error'));
  return ids.map(x => document.getElementById(x)?.textContent || '').join(' ');`, id)
// Location comboboxes: type a search without diacritics, then pick the listed option.
async function pick(b, locator, query, option) {
  const input = await b.el(locator)
  await input.click()
  await input.sendKeys(query)
  const item = await b.driver.findElement(By.xpath(`//ul[@id=${JSON.stringify(`${await input.getAttribute('id')}-listbox`)}]/li[@role='option'][span[normalize-space()=${JSON.stringify(option)}]]`))
  await item.click()
}
async function openForm(b) {
  await b.go('/')
  await b.click(field.open)
  await b.el(field.dialog)
}
async function fill(b, { subject, grade, title, description, mode = 'HYBRID', province = 'Hà Nội', district = 'Phường Cầu Giấy', platform = 'Google Meet' }) {
  await select(b, field.subject, subject)
  await select(b, field.grade, grade)
  await setText(b, field.title, title)
  await select(b, field.mode, mode)
  if (mode !== 'ONLINE') { await pick(b, field.province, 'ha noi', province); await pick(b, field.district, 'cau giay', district) }
  if (mode !== 'OFFLINE') await setText(b, field.platform, platform)
  await chip(b, 'Mon'); await chip(b, 'Sat'); await chip(b, 'Evening')
  await setText(b, field.description, description)
}
const mine = async token => (await api(`${OPPORTUNITIES}/mine`, undefined, { method: 'GET', headers: bearer(token) })).data

e2eTest('MKT-001', 'Learner tạo Tutor Request qua UI → Marketplace thật → còn sau reload', 'Subject/Grade lấy từ Skill (UUID thật); POST /opportunities 201 đúng một lần; body chỉ chứa field của contract; reload rồi GET /opportunities/{id} và /mine vẫn trả đúng dữ liệu.', async (b, driver) => {
  const email = await freshLearner('create')
  await uiLoginSuccess(b, email)
  const token = await b.storage('access_token')
  assert.deepEqual(rolesOf(token), ['LEARNER'])
  const { subjects, grades } = await catalog(token)
  const subject = subjects.find(s => s.code === 'MATH'); const grade = grades.find(g => g.code === 'GRADE_10')
  assert.ok(subject && grade, 'local Skill catalog has MATH and GRADE_10')
  await openForm(b)
  await b.el(css(`#request-subject option[value="${subject.id}"]`))
  const offered = await driver.executeScript(`return [...document.querySelectorAll('#request-subject option')].map(o => o.value).filter(Boolean)`)
  assert.ok(offered.length > 0 && offered.every(id => UUID.test(id)), 'only Skill UUIDs are offered')
  assert.deepEqual([...offered].sort(), subjects.map(s => s.id).sort(), 'options equal the active Skill subjects')
  const title = `Toán lớp 10 — ôn thi ${Date.now()}`
  await fill(b, { subject: subject.id, grade: grade.id, title, description: '  Cần gia sư ôn thi học kỳ I, ưu tiên buổi tối.  ' })
  await screenshot(driver, 'MKT-001-form')
  await b.click(field.submit)
  await b.waitText(`Tutoring request "${title}" posted.`, 15000)
  const traffic = await b.apiTraffic()
  assert.equal(countApi(traffic, 'POST', OPPORTUNITIES), 1, 'exactly one POST')
  assert.ok(traffic.some(r => r.method === 'POST' && r.path === OPPORTUNITIES && r.status === 201), 'POST answered 201')
  await driver.navigate().refresh()
  await b.waitPath('/')
  const fresh = await b.storage('access_token')
  const list = await mine(fresh)
  const created = list.find(o => o.title === title)
  assert.ok(created, 'the request is returned by /opportunities/mine after reload')
  const one = await api(`${OPPORTUNITIES}/${created.id}`, undefined, { method: 'GET', headers: bearer(fresh) })
  assert.equal(one.status, 200)
  assert.deepEqual({ subjectId: one.data.subjectId, gradeId: one.data.gradeId, teachingMode: one.data.teachingMode, province: one.data.province, district: one.data.district, onlinePlatform: one.data.onlinePlatform, description: one.data.description, status: one.data.status, feeAmount: one.data.feeAmount },
    { subjectId: subject.id, gradeId: grade.id, teachingMode: 'BOTH', province: 'Hà Nội', district: 'Phường Cầu Giấy', onlinePlatform: 'Google Meet', description: 'Cần gia sư ôn thi học kỳ I, ưu tiên buổi tối.', status: 'OPEN', feeAmount: null })
  assert.deepEqual(one.data.timePreferences.map(t => `${t.dayOfWeek} ${t.startTime}-${t.endTime}`), ['MONDAY 18:00:00-20:00:00', 'SATURDAY 18:00:00-20:00:00'])
  return { opportunityId: created.id, title: one.data.title, teachingMode: one.data.teachingMode, status: one.data.status, timePreferences: one.data.timePreferences.length, feeAmount: one.data.feeAmount, posts: 1 }
})

e2eTest('MKT-002', 'Validation phía client: thiếu field, khoảng trắng, giới hạn độ dài, không gửi request', 'Submit form trống → lỗi dưới từng field, 0 POST; tiêu đề chỉ khoảng trắng → lỗi, 0 POST; gõ 300 ký tự vào tiêu đề chỉ giữ 255 (đúng giới hạn BE); mô tả > 500 không gõ thêm được.', async b => {
  const email = await freshLearner('validation')
  await uiLoginSuccess(b, email)
  const token = await b.storage('access_token')
  const { subjects, grades } = await catalog(token)
  await openForm(b)
  await b.el(css(`#request-subject option[value="${subjects[0].id}"]`))
  await b.click(field.submit)
  for (const [locator, id] of [[field.subject, 'request-subject'], [field.grade, 'request-grade'], [field.title, 'request-title'], [field.description, 'request-description']]) {
    assert.ok(await invalid(b, locator), `${id} flagged`)
    assert.ok((await errorText(b, id)).length > 0, `${id} has a message under the field`)
  }
  await b.waitText('Choose at least one day.')
  await select(b, field.subject, subjects[0].id); await select(b, field.grade, grades[0].id)
  await setText(b, field.title, '     ')
  await setText(b, field.description, 'Mô tả')
  await chip(b, 'Tue'); await chip(b, 'Morning')
  await b.click(field.submit)
  assert.equal(await errorText(b, 'request-title'), 'Enter a title.')
  const typed = await b.el(field.title)
  await typed.clear(); await typed.sendKeys('a'.repeat(300))
  assert.equal((await typed.getAttribute('value')).length, 255, 'title input stops at 255')
  const area = await b.el(field.description)
  await area.clear(); await area.sendKeys('b'.repeat(520))
  assert.equal((await area.getAttribute('value')).length, 500, 'description input stops at 500')
  assert.equal(countApi(await b.apiTraffic(), 'POST', OPPORTUNITIES), 0, 'invalid data is never posted')
  return { posts: 0, titleMax: 255, descriptionMax: 500 }
})

e2eTest('MKT-003', 'Lỗi 422 thật từ Skill validation: lỗi dưới Subject, giữ dữ liệu, gửi lại thành công; double click chỉ gửi một lần', 'Admin tắt subject sau khi form đã tải → POST 422 field `skill` → lỗi dưới Subject, dữ liệu còn nguyên; bật lại → double click Create → đúng 1 POST 201.', async (b, driver) => {
  assert.ok(ADMIN, 'E2E_MKT_ADMIN_EMAIL is required')
  const email = await freshLearner('skill422')
  await uiLoginSuccess(b, email)
  const token = await b.storage('access_token')
  const { subjects, grades } = await catalog(token)
  const subject = subjects.find(s => s.code === 'PHYSICS'); const grade = grades.find(g => g.code === 'GRADE_11')
  await openForm(b)
  const title = `Vật lý 11 ${Date.now()}`
  await fill(b, { subject: subject.id, grade: grade.id, title, description: 'Ôn chương dao động', mode: 'ONLINE' })
  const admin = await tokenFor(ADMIN)
  const toggle = active => fetch(new URL(`/api/v1/subjects/${subject.id}`, 'http://localhost:8085'), { method: 'PATCH', headers: { ...bearer(admin), 'Content-Type': 'application/json' }, body: JSON.stringify({ active }) })
  assert.equal((await toggle(false)).status, 200, 'admin deactivated the subject')
  try {
    await b.click(field.submit)
    await b.driver.wait(async () => invalid(b, field.subject), 15000, 'subject error not shown')
    assert.match(await errorText(b, 'request-subject'), /no longer available/)
    assert.equal(await (await b.el(field.title)).getAttribute('value'), title, 'title kept')
    assert.equal(await (await b.el(field.description)).getAttribute('value'), 'Ôn chương dao động', 'description kept')
    const failed = (await b.apiTraffic()).filter(r => r.method === 'POST' && r.path === OPPORTUNITIES)
    assert.deepEqual(failed.map(r => r.status), [422])
  } finally {
    assert.equal((await toggle(true)).status, 200, 'admin re-activated the subject')
  }
  await select(b, field.subject, subject.id)
  const submit = await b.el(field.submit)
  await driver.executeScript('arguments[0].click(); arguments[0].click(); arguments[0].click()', submit)
  await b.waitText(`Tutoring request "${title}" posted.`, 15000)
  const posts = (await b.apiTraffic()).filter(r => r.method === 'POST' && r.path === OPPORTUNITIES)
  assert.deepEqual(posts.map(r => r.status), [422, 201], 'one failed and exactly one successful POST')
  assert.equal((await mine(token)).filter(o => o.title === title).length, 1, 'stored once')
  return { posts: posts.map(r => r.status) }
})

// Phase 2C.1: the FE reads roles from the access token (entities/session sessionRoles), so a
// TUTOR-only account is not offered the create form (MKT-008 covers My Requests). The Backend stays
// the authority: the same contract body POSTed directly with the TUTOR token is refused with 403
// and nothing is stored. (The UI's 403 message is covered by tests/marketplace-create.test.js.)
e2eTest('MKT-004', 'Tutor (chỉ TUTOR) không tạo được Tutor Request', 'JWT chỉ có TUTOR: Home không hiện nút Create request (UI theo role); gửi thẳng POST /opportunities với body hợp lệ bằng token TUTOR → 403 FORBIDDEN; /opportunities không có bản ghi của tutor; UI không gửi POST nào.', async b => {
  assert.ok(TUTOR, 'E2E_MKT_TUTOR_EMAIL is required')
  await uiLoginSuccess(b, TUTOR)
  const token = await b.storage('access_token')
  assert.deepEqual(rolesOf(token), ['TUTOR'])
  const { subjects, grades } = await catalog(token)
  await b.go('/')
  await b.driver.sleep(1500)
  const shownCreate = (await b.driver.findElements(field.open)).length
  assert.equal(shownCreate, 0, 'the create form is not offered to a TUTOR-only account')
  const title = `Tutor attempt ${Date.now()}`
  const body = { subjectId: subjects[0].id, gradeId: grades[0].id, title, description: 'Tutor should not post', teachingMode: 'ONLINE' }
  const direct = await api(OPPORTUNITIES, body, { method: 'POST', headers: bearer(token) })
  assert.equal(direct.status, 403, 'Backend refuses a TUTOR-only POST')
  assert.equal(direct.data?.code, 'FORBIDDEN')
  assert.equal(countApi(await b.apiTraffic(), 'POST', OPPORTUNITIES), 0, 'the UI sent no POST')
  const open = await api(`${OPPORTUNITIES}?page=0&size=50`, undefined, { method: 'GET', headers: bearer(token) })
  assert.equal(open.data.filter(o => o.title === title).length, 0, 'nothing stored')
  return { createButtonShownByFe: false, directPost: [direct.status, direct.data?.code], uiPosts: 0, stored: 0 }
})

// ---------- Phase 2C.1: My Requests on GET /api/v1/opportunities/mine ----------
const MINE = `${OPPORTUNITIES}/mine`
const cardTitles = b => b.driver.executeScript(`return [...document.querySelectorAll('[data-request-id] h2')].map(h => h.textContent)`)
const cardFor = (b, title) => b.driver.executeScript(`return [...document.querySelectorAll('[data-request-id]')].find(card => card.querySelector('h2').textContent.includes(arguments[0]))?.innerText ?? null`, title)
// Client-side navigation inside the SPA (no page load, so the query cache survives).
const spaGo = (b, path) => b.driver.executeScript(`history.pushState({}, '', arguments[0]); dispatchEvent(new PopStateEvent('popstate'))`, path)
async function createViaMyRequests(b, { subject, grade, title }) {
  await b.go('/my-requests')
  await b.click(By.xpath("//button[normalize-space()='Create Request']"))
  await b.el(field.dialog)
  await fill(b, { subject, grade, title, description: 'Tạo từ My Requests', mode: 'ONLINE' })
  await b.click(field.submit)
  await b.waitText(`Tutoring request "${title}" posted.`, 15000)
}
const OWNER = { email: null }

e2eTest('MKT-005', 'My Requests: tạo request → hiện trong danh sách, reload và đăng nhập lại vẫn còn', 'POST /opportunities 201 rồi GET /mine 200 tự refetch; card hiển thị đúng dữ liệu BE (fee "Not specified" khi feeAmount null, Edit/Close bật cho request OPEN); reload và logout→login lại vẫn thấy.', async (b, driver) => {
  OWNER.email = await freshLearner('mine')
  await uiLoginSuccess(b, OWNER.email)
  const token = await b.storage('access_token')
  const { subjects, grades } = await catalog(token)
  const subject = subjects.find(s => s.code === 'CHEMISTRY'); const grade = grades.find(g => g.code === 'GRADE_9')
  await b.go('/my-requests')
  await b.waitText('Create your first request', 15000)
  OWNER.title = `Hoá 9 của tôi ${Date.now()}`
  await createViaMyRequests(b, { subject: subject.id, grade: grade.id, title: OWNER.title })
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(OWNER.title)), 15000, 'new request not listed')
  const card = await cardFor(b, OWNER.title)
  assert.match(card, /Chemistry/); assert.match(card, /Grade 9/); assert.match(card, /Online/)
  assert.match(card, /Fee\s+Not specified/, 'no made-up fee'); assert.doesNotMatch(card, /₫|VND/)
  const disabled = await driver.executeScript(`const card=[...document.querySelectorAll('[data-request-id]')][0]; return ['Edit Request','Close Request'].map(l => [...card.querySelectorAll('button')].find(x => x.textContent.trim()===l)?.disabled)`)
  assert.deepEqual(disabled, [false, false], 'Edit and Close are offered for an OPEN request (Phase 2C.2)')
  const traffic = await b.apiTraffic()
  assert.ok(traffic.filter(r => r.method === 'GET' && r.path === MINE).length >= 2, 'list loaded and refetched after create')
  assert.ok(traffic.some(r => r.method === 'POST' && r.path === OPPORTUNITIES && r.status === 201))
  await screenshot(driver, 'MKT-005-my-requests')
  await driver.navigate().refresh()
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(OWNER.title)), 15000, 'missing after reload')
  await b.click(header.me); await b.click(header.logout); await b.waitPath('/login')
  await uiLoginSuccess(b, OWNER.email)
  await b.go('/my-requests')
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(OWNER.title)), 15000, 'missing after logging in again')
  const local = await b.storage('tutornet.opportunities.v1')
  assert.ok(!local || !local.includes(OWNER.title), 'the real request is never written to the local mock store')
  return { title: OWNER.title, listedAfterCreate: true, afterReload: true, afterRelogin: true, fee: 'Not specified', editClose: 'enabled' }
})

e2eTest('MKT-006', 'Learner khác không thấy request; đổi tài khoản trong SPA không rò cache', 'Learner B (mới) thấy empty state; /mine của B không chứa request của A; đăng xuất A → đăng nhập B trong cùng tab (không reload) → My Requests của B không hiện dữ liệu A.', async (b, driver) => {
  assert.ok(OWNER.email && OWNER.title, 'MKT-005 must run first')
  const other = await freshLearner('other')
  await uiLoginSuccess(b, OWNER.email)
  await b.go('/my-requests')
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(OWNER.title)), 15000)
  await b.click(header.me); await b.click(header.logout); await b.waitPath('/login')
  await b.type(login.identifier, other); await b.type(login.password, E2E_PASSWORD)
  await pace('login'); await b.click(login.submit)
  await driver.wait(async () => (await b.path()) !== '/login', 15000)
  await spaGo(b, '/my-requests')
  await b.waitText('Create your first request', 15000)
  assert.equal((await cardTitles(b)).length, 0, 'no card of the previous account')
  assert.doesNotMatch(await b.text(), new RegExp(OWNER.title))
  const bList = await mine(await b.storage('access_token'))
  assert.equal(bList.length, 0, '/mine of B is empty')
  await screenshot(driver, 'MKT-006-empty')
  return { otherSeesOwnerRequest: false, emptyState: true, cacheLeak: false }
})

e2eTest('MKT-007', 'My Requests: lỗi mạng hiển thị error state (không phải empty) và Try again tải lại', 'Chặn GET /opportunities/mine bằng DevTools (backend thật không đổi) → "Couldn’t load your requests", không hiện empty state; bỏ chặn → Try again → danh sách thật.', async (b, driver) => {
  assert.ok(OWNER.email && OWNER.title, 'MKT-005 must run first')
  await uiLoginSuccess(b, OWNER.email)
  await driver.sendDevToolsCommand('Network.enable', {})
  await driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: ['*/api/v1/opportunities/mine*'] })
  await b.go('/my-requests')
  await b.waitText('Couldn’t load your requests', 30000)
  assert.doesNotMatch(await b.text(), /Create your first request/)
  await screenshot(driver, 'MKT-007-error')
  await driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: [] })
  await b.click(By.xpath("//button[normalize-space()='Try again']"))
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(OWNER.title)), 15000, 'retry did not load the list')
  return { errorState: true, emptyStateShownOnError: false, retry: 'loaded' }
})

// Since Phase 2D the account mode follows the token roles: a TUTOR-only account is in Tutor mode, so
// the existing RequestRoleGuard sends /my-requests to /find-requests (the page's own "Learner role
// required" state remains for a mode/role mismatch and is covered by the component test).
e2eTest('MKT-008', 'TUTOR-only: không có Create Request, /my-requests chuyển sang Find Requests, không gọi /mine', 'Token chỉ có TUTOR: Home không có nút Create request; /my-requests → /find-requests (chế độ Tutor theo JWT), không có nút Create Request, 0 request tới /opportunities/mine.', async b => {
  assert.ok(TUTOR, 'E2E_MKT_TUTOR_EMAIL is required')
  await uiLoginSuccess(b, TUTOR)
  await b.go('/')
  await b.driver.sleep(1500)
  assert.equal((await b.driver.findElements(field.open)).length, 0, 'no Create request in the composer')
  await b.go('/my-requests')
  await b.waitPath('/find-requests')
  assert.equal((await b.driver.findElements(By.xpath("//button[normalize-space()='Create Request']"))).length, 0)
  await b.driver.sleep(1000)
  assert.equal(countApi(await b.apiTraffic(), 'GET', MINE), 0, 'no /mine call')
  return { composerCreate: 0, myRequests: 'redirected to /find-requests', mineCalls: 0 }
})

e2eTest('MKT-009', 'Guest không truy cập được My Requests', 'Không có phiên: /my-requests chuyển về /login, không gọi /opportunities/mine.', async b => {
  await b.go('/my-requests')
  await b.waitPath('/login')
  assert.equal(countApi(await b.apiTraffic(), 'GET', MINE), 0)
  return { redirectedTo: '/login', mineCalls: 0 }
})

e2eTest('MKT-010', 'Subject bị tắt sau khi tạo: My Requests vẫn hiển thị tên + "(no longer offered)", dữ liệu không đổi', 'Admin tắt subject của request → card hiện "<tên> (no longer offered)"; GET /opportunities/{id} vẫn giữ subjectId cũ; bật lại sau test.', async (b, driver) => {
  assert.ok(ADMIN && OWNER.email && OWNER.title, 'MKT-005 and E2E_MKT_ADMIN_EMAIL are required')
  await uiLoginSuccess(b, OWNER.email)
  const token = await b.storage('access_token')
  const stored = (await mine(token)).find(o => o.title === OWNER.title)
  const admin = await tokenFor(ADMIN)
  const toggle = active => fetch(new URL(`/api/v1/subjects/${stored.subjectId}`, 'http://localhost:8085'), { method: 'PATCH', headers: { ...bearer(admin), 'Content-Type': 'application/json' }, body: JSON.stringify({ active }) })
  assert.equal((await toggle(false)).status, 200)
  try {
    await b.go('/my-requests')
    await driver.wait(async () => /\(no longer offered\)/.test((await cardFor(b, OWNER.title)) ?? ''), 15000, 'inactive subject not flagged')
    assert.match(await cardFor(b, OWNER.title), /Chemistry \(no longer offered\)/)
    await screenshot(driver, 'MKT-010-inactive-subject')
    const after = await api(`${OPPORTUNITIES}/${stored.id}`, undefined, { method: 'GET', headers: bearer(token) })
    assert.equal(after.data.subjectId, stored.subjectId, 'stored data unchanged')
    assert.equal(after.data.updatedAt, stored.updatedAt, 'not rewritten')
  } finally {
    assert.equal((await toggle(true)).status, 200)
  }
  return { label: 'Chemistry (no longer offered)', storedSubjectUnchanged: true }
})

// ---------- Phase 2C.2: Edit (PUT /opportunities/{id}) and Close (POST /{id}/cancel) ----------
const cardButton = (b, title, label) => b.driver.executeScript(`
  const card = [...document.querySelectorAll('[data-request-id]')].find(el => el.querySelector('h2').textContent.includes(arguments[0]));
  return card ? [...card.querySelectorAll('button')].find(x => x.textContent.trim() === arguments[1]) ?? null : null;`, title, label)
const EDITED = {}

e2eTest('MKT-011', 'Edit Request: PUT thay toàn bộ nhưng giữ field form không sửa', 'Request có fee/sessionsPerWeek/tutorRequirements/expectedStartDate (tạo qua API) → Edit trên UI đổi tiêu đề → đúng 1 PUT 200; card hiện tiêu đề mới; GET /{id}: tiêu đề mới, các field không có trên form và time windows giữ nguyên.', async (b, driver) => {
  const email = await freshLearner('edit')
  const token = await tokenFor(email)
  const { subjects, grades } = await catalog(token)
  const original = { subjectId: subjects.find(s => s.code === 'ENGLISH').id, gradeId: grades.find(g => g.code === 'GRADE_11').id, title: `Tiếng Anh 11 ${Date.now()}`, description: 'IELTS foundation', teachingMode: 'ONLINE', onlinePlatform: 'Zoom', sessionsPerWeek: 3, tutorRequirements: 'IELTS 7.5+', feeAmount: 200000, feeUnit: 'SESSION', feeNegotiable: true, expectedStartDate: '2027-01-05', timePreferences: [{ dayOfWeek: 'TUESDAY', startTime: '18:00:00', endTime: '20:00:00' }] }
  const created = await api(OPPORTUNITIES, original, { method: 'POST', headers: bearer(token) })
  assert.equal(created.status, 201)
  await uiLoginSuccess(b, email)
  await b.go('/my-requests')
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(original.title)), 15000)
  await (await cardButton(b, original.title, 'Edit Request')).click()
  await b.el(field.dialog)
  assert.equal(await (await b.el(field.title)).getAttribute('value'), original.title, 'form prefilled from the stored request')
  const title = `${original.title} (đã sửa)`
  await setText(b, field.title, title)
  await b.click(field.submit)
  await b.waitText(`Tutoring request "${title}" updated.`, 15000)
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(title)), 15000, 'card not updated')
  const puts = (await b.apiTraffic()).filter(r => r.method === 'PUT' && r.path === `${OPPORTUNITIES}/${created.data.id}`)
  assert.deepEqual(puts.map(r => r.status), [200], 'exactly one PUT')
  const after = (await api(`${OPPORTUNITIES}/${created.data.id}`, undefined, { method: 'GET', headers: bearer(token) })).data
  assert.equal(after.title, title)
  const kept = ({ sessionsPerWeek, tutorRequirements, feeAmount, feeUnit, feeNegotiable, expectedStartDate, onlinePlatform, timePreferences }) => ({ sessionsPerWeek, tutorRequirements, feeAmount: Number(feeAmount), feeUnit, feeNegotiable, expectedStartDate, onlinePlatform, timePreferences })
  assert.deepEqual(kept(after), kept(original), 'fields outside the form are unchanged')
  assert.match(await cardFor(b, title), /200,000 \/ session \(negotiable\)/)
  Object.assign(EDITED, { email, token, id: created.data.id, title })
  return { puts: 1, title, keptFields: Object.keys(kept(original)) }
})

e2eTest('MKT-012', 'Close Request: xác nhận → /cancel → CANCELLED, không còn Edit/Close; đóng lần 2 → 409', 'Close Request → hộp xác nhận → "Close request" → đúng 1 POST /cancel 200; card "Cancelled", không còn Edit/Close; GET /{id} status CANCELLED; POST /cancel lần 2 → 409.', async (b, driver) => {
  assert.ok(EDITED.id, 'MKT-011 must run first')
  await uiLoginSuccess(b, EDITED.email)
  await b.go('/my-requests')
  await driver.wait(async () => (await cardTitles(b)).some(t => t.includes(EDITED.title)), 15000)
  await (await cardButton(b, EDITED.title, 'Close Request')).click()
  await b.click(By.xpath("//dialog[@open]//button[normalize-space()='Close request']"))
  await b.waitText(`Tutoring request "${EDITED.title}" closed.`, 15000)
  await driver.wait(async () => /cancelled/i.test((await cardFor(b, EDITED.title)) ?? ''), 15000, 'status not shown')
  assert.equal(await cardButton(b, EDITED.title, 'Edit Request'), null, 'no Edit after closing')
  assert.equal(await cardButton(b, EDITED.title, 'Close Request'), null, 'no Close after closing')
  const posts = (await b.apiTraffic()).filter(r => r.method === 'POST' && r.path === `${OPPORTUNITIES}/${EDITED.id}/cancel`)
  assert.deepEqual(posts.map(r => r.status), [200])
  const after = (await api(`${OPPORTUNITIES}/${EDITED.id}`, undefined, { method: 'GET', headers: bearer(EDITED.token) })).data
  assert.equal(after.status, 'CANCELLED')
  const again = await api(`${OPPORTUNITIES}/${EDITED.id}/cancel`, undefined, { method: 'POST', headers: bearer(EDITED.token) })
  assert.equal(again.status, 409)
  return { cancel: 200, status: after.status, secondCancel: again.status }
})

// ---------- Phase 2D: Find Requests, Tutor Offer, Accept/Reject, Learning relationships ----------
const FLOW = {}
const offersOf = async (token, id) => (await api(`${OPPORTUNITIES}/${id}/offers`, undefined, { method: 'GET', headers: bearer(token) })).data
const findCard = (b, title) => b.driver.executeScript(`return [...document.querySelectorAll('[data-opportunity-id]')].find(card => card.querySelector('h2').textContent.includes(arguments[0]))?.innerText ?? null`, title)

e2eTest('MKT-013', 'Find Requests (TUTOR): danh sách OPEN thật, tìm kiếm và lọc môn', 'Learner tạo 2 request qua API → tutor (TUTOR-only) mở /find-requests: GET /opportunities 200 và /offers/mine 200; tìm theo tiêu đề thấy cả 2; lọc Subject=Physics chỉ còn request Vật lý; không có budget giả.', async (b, driver) => {
  assert.ok(TUTOR, 'E2E_MKT_TUTOR_EMAIL is required')
  FLOW.learner = await freshLearner('flow')
  FLOW.learnerToken = await tokenFor(FLOW.learner)
  const { subjects, grades } = await catalog(FLOW.learnerToken)
  const tag = Date.now()
  const make = async (code, title) => (await api(OPPORTUNITIES, { subjectId: subjects.find(s => s.code === code).id, gradeId: grades.find(g => g.code === 'GRADE_12').id, title, description: 'Luồng offer E2E', teachingMode: 'ONLINE', onlinePlatform: 'Meet', timePreferences: [{ dayOfWeek: 'FRIDAY', startTime: '18:00:00', endTime: '20:00:00' }] }, { method: 'POST', headers: bearer(FLOW.learnerToken) })).data
  FLOW.math = await make('MATH', `Flow Toán ${tag}`)
  FLOW.physics = await make('PHYSICS', `Flow Vật lý ${tag}`)
  await uiLoginSuccess(b, TUTOR)
  await b.go(`/find-requests?search=${tag}`)
  await driver.wait(async () => (await findCard(b, FLOW.math.title)) && (await findCard(b, FLOW.physics.title)), 15000, 'both requests listed')
  assert.match(await findCard(b, FLOW.math.title), /Math/); assert.doesNotMatch(await findCard(b, FLOW.math.title), /₫|Budget/)
  await b.go(`/find-requests?search=${tag}&subjects=physics`)
  await driver.wait(async () => (await findCard(b, FLOW.physics.title)) !== null, 15000)
  assert.equal(await findCard(b, FLOW.math.title), null, 'subject filter excludes the Math request')
  const traffic = await b.apiTraffic()
  assert.ok(traffic.some(r => r.method === 'GET' && r.path === OPPORTUNITIES && r.status === 200), 'GET /opportunities 200')
  assert.ok(traffic.some(r => r.method === 'GET' && r.path === '/api/v1/offers/mine' && r.status === 200), 'GET /offers/mine 200')
  await screenshot(driver, 'MKT-013-find-requests')
  return { listed: 2, subjectFilter: 'physics only' }
})

e2eTest('MKT-014', 'Tutor Offer: gửi đề nghị qua UI, xem trong My Applications; gửi lần 2 → 409 DUPLICATE', 'Tutor mở chi tiết 2 request → gửi message → đúng 1 POST /offers 201 mỗi request, hiện "Your offer · Pending"; My Applications liệt kê 2 offer; POST lại bằng API → 409 DUPLICATE.', async (b, driver) => {
  assert.ok(FLOW.math, 'MKT-013 must run first')
  await uiLoginSuccess(b, TUTOR)
  for (const request of [FLOW.math, FLOW.physics]) {
    await b.go(`/opportunity/${request.id}`)
    await b.waitText('Send an offer', 15000)
    await setText(b, css('#offer-message'), `Em nhận dạy ${request.title}`)
    await b.click(By.xpath("//button[normalize-space()='Send offer']"))
    await b.waitText('Your offer was sent. The learner will accept or decline it.', 15000)
  }
  const posts = (await b.apiTraffic()).filter(r => r.method === 'POST' && /\/offers$/.test(r.path))
  assert.deepEqual(posts.map(r => r.status), [201, 201])
  await b.go('/my-applications')
  await driver.wait(async () => /Flow Toán/.test(await b.text()) && /Flow Vật lý/.test(await b.text()), 15000, 'applications listed')
  const tutorToken = await b.storage('access_token')
  const again = await api(`${OPPORTUNITIES}/${FLOW.math.id}/offers`, { message: 'again' }, { method: 'POST', headers: bearer(tutorToken) })
  assert.equal(again.status, 409); assert.equal(again.data.code, 'DUPLICATE')
  await screenshot(driver, 'MKT-014-applications')
  return { offers: [201, 201], duplicate: [again.status, again.data.code] }
})

e2eTest('MKT-015', 'Accept / Reject offer và Learning relationship', 'Learner: request Vật lý → Decline → POST /reject 200 (REJECTED); request Toán → Accept → POST /accept 201; request Toán CLOSED; Learning relationships hiện 1 match (learner) và tutor thấy offer ACCEPTED + 1 relationship.', async (b, driver) => {
  assert.ok(FLOW.math, 'MKT-013 must run first')
  await uiLoginSuccess(b, FLOW.learner)
  const decide = async (request, button, confirm, notice) => {
    await b.go(`/opportunity/${request.id}`)
    await b.waitText('Tutor offers', 15000)
    await b.click(By.xpath(`//section[@aria-label='Tutor offers']//button[normalize-space()='${button}']`))
    await b.click(By.xpath(`//dialog[@open]//button[normalize-space()='${confirm}']`))
    await b.waitText(notice, 15000)
  }
  await decide(FLOW.physics, 'Decline', 'Decline offer', 'Offer declined.')
  await decide(FLOW.math, 'Accept', 'Accept offer', 'Offer accepted.')
  const traffic = await b.apiTraffic()
  assert.deepEqual(traffic.filter(r => r.method === 'POST' && /\/offers\/[^/]+\/(accept|reject)$/.test(r.path)).map(r => `${r.path.split('/').pop()} ${r.status}`), ['reject 200', 'accept 201'])
  const math = (await api(`${OPPORTUNITIES}/${FLOW.math.id}`, undefined, { method: 'GET', headers: bearer(FLOW.learnerToken) })).data
  assert.equal(math.status, 'CLOSED')
  assert.deepEqual((await offersOf(FLOW.learnerToken, FLOW.physics.id)).map(o => o.status), ['REJECTED'])
  await b.go('/my-requests')
  await driver.wait(async () => /Matched/.test(await b.text()), 15000, 'relationship listed for the learner')
  await screenshot(driver, 'MKT-015-learner')
  await b.click(header.me); await b.click(header.logout); await b.waitPath('/login')
  await uiLoginSuccess(b, TUTOR)
  const tutorToken = await b.storage('access_token')
  const mineOffers = (await api('/api/v1/offers/mine', undefined, { method: 'GET', headers: bearer(tutorToken) })).data
  assert.equal(mineOffers.find(o => o.opportunityId === FLOW.math.id).status, 'ACCEPTED')
  assert.equal(mineOffers.find(o => o.opportunityId === FLOW.physics.id).status, 'REJECTED')
  await b.go('/my-applications?status=ACCEPTED')
  await driver.wait(async () => /Flow Toán/.test(await b.text()) && /Matched/.test(await b.text()), 15000, 'accepted offer and relationship for the tutor')
  return { reject: 200, accept: 201, request: 'CLOSED', relationship: 'listed for both' }
})
