// PRO — Learner Profile against the real stack: Identity → Kafka provisioning → Profile
// Service (+ S3-compatible storage), through the app's shared Axios client and VITE_API_URL.
// Fixtures only create accounts or set a name through the same public API; nothing is mocked.
import assert from 'node:assert/strict'
import { writeFileSync, mkdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { deflateSync } from 'node:zlib'
import { Buffer } from 'node:buffer'
import { By } from 'selenium-webdriver'
import { e2eTest, countApi } from '../helpers/harness.js'
import { api, createVerifiedAccount, loginApi } from '../helpers/backend.js'
import { uiLoginSuccess } from '../helpers/flows.js'
import { header, profile, education, DEMO_IDENTITY } from '../pages/locators.js'
import { BASE_URL, emailFor, RUN_DIR } from '../config.js'

const ME = '/api/v1/profiles/me'
const sleep = ms => new Promise(r => setTimeout(r, ms))
const subjectOf = token => JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString()).sub
const rolesOf = token => JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString()).roles

// A valid 2x2 PNG and a text file named .png (the browser reports image/png; Profile rejects it).
function png() {
  const table = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0 })
  const crc = bytes => { let x = 0xffffffff; for (const v of bytes) x = table[(x ^ v) & 255] ^ (x >>> 8); return (x ^ 0xffffffff) >>> 0 }
  const chunk = (type, data) => { const len = Buffer.alloc(4); len.writeUInt32BE(data.length); const body = Buffer.concat([Buffer.from(type), data]); const sum = Buffer.alloc(4); sum.writeUInt32BE(crc(body)); return Buffer.concat([len, body, sum]) }
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(2, 0); ihdr.writeUInt32BE(2, 4); ihdr[8] = 8; ihdr[9] = 2
  const row = Buffer.from([0, 200, 40, 60, 200, 40, 60])
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', deflateSync(Buffer.concat([row, row]))), chunk('IEND', Buffer.alloc(0))])
}
mkdirSync(RUN_DIR, { recursive: true })
const AVATAR = resolve(RUN_DIR, 'profile-avatar.png')
const NOT_AN_IMAGE = resolve(RUN_DIR, 'profile-not-an-image.png')
writeFileSync(AVATAR, png())
writeFileSync(NOT_AN_IMAGE, 'this is not an image')

// Real Profile reads/writes outside the browser, with the account's own Identity token.
async function tokenFor(account) {
  const result = await loginApi(account.email, account.password)
  assert.equal(result.status, 200, 'fixture login')
  return result.data.accessToken
}
const getMe = token => api(ME, undefined, { method: 'GET', headers: { Authorization: `Bearer ${token}` } })
async function waitProvisioned(token) {
  for (let i = 0; i < 40; i++) {
    const res = await getMe(token)
    if (res.status === 200) return res.data
    assert.equal(res.data?.code, 'PROFILE_NOT_READY', `unexpected ${res.status}`)
    await sleep(750)
  }
  throw new Error('profile was not provisioned within 30 s')
}
async function setName(account, fullName) {
  const token = await tokenFor(account)
  await waitProvisioned(token)
  const res = await fetch(new URL(ME, BASE_URL), { method: 'PATCH', headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/merge-patch+json' }, body: JSON.stringify({ fullName }) })
  assert.equal(res.status, 200, 'fixture name')
}
const browserToken = b => b.storage('access_token')
async function putAvatar(account) {
  const token = await tokenFor(account)
  await waitProvisioned(token)
  const form = new FormData()
  form.append('file', new Blob([png()], { type: 'image/png' }), 'avatar.png')
  const res = await fetch(new URL(`${ME}/avatar`, BASE_URL), { method: 'PUT', headers: { Authorization: `Bearer ${token}` }, body: form })
  assert.equal(res.status, 200, 'fixture avatar')
}
const avatarImage = (b, name) => b.driver.findElements(By.css(`main img[alt="${name} profile photo"]`))
async function waitAvatarLoaded(b, name) {
  const image = await b.driver.wait(async () => (await avatarImage(b, name))[0], 15000, 'avatar image not rendered')
  await b.driver.wait(async () => b.driver.executeScript('return arguments[0].complete && arguments[0].naturalWidth > 0', image), 10000, 'avatar image did not load')
  return image
}
const avatarLinkCalls = traffic => traffic.filter(r => r.method === 'GET' && /^\/api\/v1\/profiles\/[0-9a-f-]{36}\/avatar$/.test(r.path))

// Runs `body` in the page with the app's own Profile API module (shared Axios client).
function inPage(b, body, ...args) {
  return b.driver.executeAsyncScript(`
    const done = arguments[arguments.length - 1];
    const args = Array.prototype.slice.call(arguments, 0, -1);
    import('/src/entities/profile/api/profileApi.js')
      .then(profile => (async () => { ${body} })())
      .then(done, e => done({ error: String(e && e.stack || e), status: e?.response?.status ?? null, code: e?.response?.data?.code ?? null }));`, ...args)
}
const selectOption = async (b, selectId, value) => {
  const option = await b.el(By.css(`#${selectId} option[value="${value}"]`))
  await option.click()
}
async function attach(b, inputId, path) {
  const input = await b.driver.findElement(By.id(inputId))
  await b.driver.executeScript('arguments[0].classList.remove("hidden")', input)
  await input.sendKeys(path)
}
async function firstLocationId(b) {
  const select = await b.el(By.css('#profile-location, #location'))
  await b.driver.wait(async () => (await select.findElements(By.css('option'))).length > 1, 10000, 'locations from Profile did not load')
  return (await select.findElements(By.css('option')))[1].getAttribute('value')
}

const fresh = tag => createVerifiedAccount(emailFor(`profile-${tag}`))

e2eTest('PRO-001', 'Đăng ký mới → Kafka provisioning → GET profiles/me', 'Tài khoản mới: /me tải Profile thật (PENDING; 0 of 2 required details), GET /profiles/me 200 cùng userId với JWT; không có dữ liệu demo.', async b => {
  const account = await fresh('provision')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.waitText('0 of 2 required details', 30000)
  await b.waitText('Incomplete — add: Full name, Current grade')
  const traffic = await b.apiTraffic()
  assert.ok(traffic.some(r => r.method === 'GET' && r.path === ME && r.status === 200), 'GET /profiles/me 200 from the app')
  const token = await browserToken(b)
  const me = (await getMe(token)).data
  assert.equal(me.userId, subjectOf(token))
  assert.equal(me.fullName, null); assert.equal(me.onboardingStatus, 'PENDING'); assert.equal(me.learner, null)
  assert.doesNotMatch(await b.text(), DEMO_IDENTITY)
  assert.doesNotMatch(await b.text(), /\(mock\)/)
  return { profileStatus: me.onboardingStatus, sameUser: true, gets: countApi(traffic, 'GET', ME) }
})

e2eTest('PRO-002', 'Cập nhật Personal Information và persistence', 'Edit Profile: tên, location (từ /locations), bio được PATCH; phone disabled không gửi; reload vẫn còn; BE trả COMPLETED.', async b => {
  const account = await fresh('personal')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.click(profile.edit)
  assert.equal(await (await b.el(profile.phone)).isEnabled(), false, 'phone is not supported (BE-013)')
  const locationId = await firstLocationId(b)
  const name = `Learner ${Date.now()}`
  await b.type(profile.name, name)
  await selectOption(b, 'profile-location', locationId)
  await b.type(profile.bio, 'Học Toán lớp 9')
  await b.click(profile.save)
  await b.waitText('Profile updated.')
  await b.driver.navigate().refresh()
  await b.waitText(name, 15000)
  await b.waitText('Học Toán lớp 9')
  const me = (await getMe(await browserToken(b))).data
  assert.equal(me.fullName, name); assert.equal(me.bio, 'Học Toán lớp 9'); assert.equal(me.location?.id, locationId); assert.equal(me.onboardingStatus, 'COMPLETED')
  assert.equal(countApi(await b.apiTraffic(), 'PATCH', ME), 1)
  return { fullName: me.fullName, location: me.location, onboardingStatus: me.onboardingStatus }
})

e2eTest('PRO-003', 'Validation phía client: tên trống', 'Xóa tên rồi Save: báo lỗi, không gửi PATCH, dữ liệu BE không đổi.', async b => {
  const account = await fresh('validation')
  await setName(account, 'Validation Learner')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.waitText('Validation Learner', 15000)
  await b.click(profile.edit)
  await b.type(profile.name, '   ')
  await b.click(profile.save)
  await b.waitText('Enter your full name')
  assert.equal(countApi(await b.apiTraffic(), 'PATCH', ME), 0)
  assert.equal((await getMe(await browserToken(b))).data.fullName, 'Validation Learner')
  return { patches: 0 }
})

e2eTest('PRO-004', 'Learner Profile + avatar lên storage thật', 'Chọn lớp + location, đính ảnh PNG → PATCH + PUT avatar; về /me 2 of 2 required details; ảnh hiển thị từ signed URL; reload vẫn còn; subjects/goal disabled.', async b => {
  const account = await fresh('learner')
  await setName(account, 'Avatar Learner')
  await uiLoginSuccess(b, account.email)
  await b.go('/learn/complete-profile?next=profile')
  const locationId = await firstLocationId(b)
  assert.equal(await (await b.el(By.css('#learner-subjects'))).getAttribute('disabled'), 'true', 'subjects are not supported (BE-013)')
  assert.equal(await (await b.el(By.id('learningGoal'))).isEnabled(), false, 'learning goal is not supported (BE-013)')
  await selectOption(b, 'grade', '9')
  await selectOption(b, 'location', locationId)
  await attach(b, 'learnerAvatar', AVATAR)
  await b.click(profile.finish)
  await b.waitPath('/me', 20000)
  await b.waitText('2 of 2 required details', 15000)
  await b.waitText('Grade 9')
  const image = await b.driver.wait(async () => (await b.driver.findElements(By.css('img[alt="Avatar Learner profile photo"]')))[0], 15000, 'avatar image not rendered')
  await b.driver.wait(async () => b.driver.executeScript('return arguments[0].complete && arguments[0].naturalWidth > 0', image), 10000, 'avatar image did not load')
  const src = await image.getAttribute('src')
  const me = (await getMe(await browserToken(b))).data
  assert.equal(me.learner.currentGrade, 'Grade 9'); assert.deepEqual(me.learner.missingFields, []); assert.equal(me.location.id, locationId)
  assert.match(me.avatarUrl, /^\/api\/v1\/profiles\/[0-9a-f-]{36}\/avatar$/)
  const traffic = await b.apiTraffic()
  assert.ok(traffic.some(r => r.method === 'PUT' && r.path === `${ME}/avatar` && r.status === 200), 'PUT avatar 200')
  await b.driver.navigate().refresh()
  await b.waitText('2 of 2 required details', 15000)
  return { currentGrade: me.learner.currentGrade, visibility: me.learner.visibility, avatarPath: me.avatarUrl.replace(/[0-9a-f-]{36}/, '<id>'), signedOrigin: new URL(src).origin }
})

e2eTest('PRO-005', 'Ảnh không hợp lệ: FE chặn như FileValidation, BE vẫn từ chối', 'File văn bản đặt tên .png: lỗi inline dưới ô ảnh, không gửi PUT avatar; thông tin learner vẫn lưu; gửi thẳng file đó qua API client chung → 422 VALIDATION_FAILED (file).', async b => {
  const account = await fresh('bad-avatar')
  await setName(account, 'Bad Avatar Learner')
  await uiLoginSuccess(b, account.email)
  await b.go('/learn/complete-profile?next=profile')
  const locationId = await firstLocationId(b)
  await attach(b, 'learnerAvatar', NOT_AN_IMAGE)
  await b.waitText('Please choose a JPG or PNG image up to 5 MB.')
  assert.equal(await (await b.driver.findElement(By.id('learnerAvatar'))).getAttribute('aria-invalid'), 'true')
  await selectOption(b, 'grade', '8')
  await selectOption(b, 'location', locationId)
  await b.click(profile.finish)
  await b.waitPath('/me', 20000)
  const traffic = await b.apiTraffic()
  assert.equal(traffic.filter(r => r.method === 'PUT' && r.path === `${ME}/avatar`).length, 0, 'no upload of a rejected file')
  const me = (await getMe(await browserToken(b))).data
  assert.equal(me.avatarUrl, null); assert.equal(me.learner.currentGrade, 'Grade 8')
  const backend = await inPage(b, `
    try { await profile.uploadAvatar(new File([new TextEncoder().encode('this is not an image')], 'x.png', { type: 'image/png' })); return { status: 200 } }
    catch (e) { return { status: e.response.status, code: e.response.data.code, fields: e.response.data.fieldErrors.map(f => f.field) } }`)
  assert.deepEqual(backend, { status: 422, code: 'VALIDATION_FAILED', fields: ['file'] })
  return { uiUpload: 'blocked', learnerSaved: me.learner.currentGrade, backendDirect: backend }
})

e2eTest('PRO-006', 'Account isolation trong cùng tab', 'A đăng nhập, xem Profile; logout; B đăng nhập cùng tab: không thấy dữ liệu A, GET /profiles/me là của B; storage không chứa dữ liệu Profile.', async b => {
  const [a, other] = [await fresh('isolation-a'), await fresh('isolation-b')]
  const nameA = `Isolation A ${Date.now()}`
  await setName(a, nameA)
  await uiLoginSuccess(b, a.email)
  await b.go('/me')
  await b.waitText(nameA, 15000)
  const subjectA = subjectOf(await browserToken(b))
  await b.click(header.me)
  await b.click(header.logout)
  await b.waitPath('/login')
  // Only completed HTTP 200 responses count; requests the app cancelled (status null, e.g. on
  // a session change or a Strict Mode remount) are recorded separately and never counted.
  const okGets = traffic => traffic.filter(r => r.method === 'GET' && r.path === ME && r.status === 200).length
  const cancelledGets = traffic => traffic.filter(r => r.method === 'GET' && r.path === ME && r.status === null).length
  const beforeTraffic = await b.apiTraffic()
  const before = okGets(beforeTraffic)
  // Same tab, no reload: the in-memory cache must not carry account A into account B.
  await uiLoginSuccess(b, other.email)
  await b.driver.wait(async () => okGets(await b.apiTraffic()) > before, 30000, 'no HTTP 200 for GET /profiles/me after account B signed in')
  const tokenB = await browserToken(b)
  assert.notEqual(subjectOf(tokenB), subjectA, 'the browser session is account B')
  const profileB = (await getMe(tokenB)).data
  assert.equal(profileB.userId, subjectOf(tokenB)); assert.equal(profileB.fullName, null)
  assert.doesNotMatch(await b.text(), new RegExp(nameA), 'Home after re-login shows no data of account A')
  await b.click(header.me)
  await b.click(header.myProfile)
  await b.waitPath('/me')
  await b.waitText('0 of 2 required details', 30000)
  assert.doesNotMatch(await b.text(), new RegExp(nameA))
  const token = await browserToken(b)
  const me = (await getMe(token)).data
  assert.equal(me.userId, subjectOf(token)); assert.equal(me.fullName, null)
  const stored = await b.driver.executeScript('return JSON.stringify([Object.entries(localStorage), Object.entries(sessionStorage)])')
  assert.doesNotMatch(stored, new RegExp(nameA), 'no Profile data persisted in browser storage')
  const traffic = await b.apiTraffic()
  return { accountBSeesA: false, storageClean: true, profileOkAfterLogin: okGets(traffic) - before, cancelledRequests: cancelledGets(traffic), accountB: 'PENDING, fullName null' }
})

e2eTest('PRO-007', 'Educations CRUD và xóa avatar theo contract', 'Qua API client chung trong trình duyệt: tạo/sửa/xóa education, xóa lần 2 → 404 RESOURCE_NOT_FOUND; xóa avatar → avatarUrl null.', async b => {
  const account = await fresh('educations')
  await uiLoginSuccess(b, account.email)
  await waitProvisioned(await browserToken(b))
  const result = await inPage(b, `
    const created = await profile.createEducation({ institutionName: 'Da Nang University of Technology', degree: 'BSc', startYear: 2022, endYear: 2026 });
    const listed = await profile.listEducations();
    const patched = await profile.updateEducation(created.id, { degree: null, fieldOfStudy: 'Computer Science' });
    const me = await profile.getMyProfile();
    await profile.deleteEducation(created.id);
    let second = null; try { await profile.deleteEducation(created.id) } catch (e) { second = [e.response.status, e.response.data.code] }
    let invalid = null; try { await profile.createEducation({ institutionName: 'X', startYear: 2026, endYear: 2020 }) } catch (e) { invalid = [e.response.status, e.response.data.code, e.response.data.fieldErrors.map(f => f.field)] }
    const blob = await (await fetch(args[0])).blob();
    await profile.uploadAvatar(new File([blob], 'a.png', { type: 'image/png' }));
    const withAvatar = (await profile.getMyProfile()).avatarUrl;
    await profile.deleteAvatar();
    const after = await profile.getMyProfile();
    return { listed: listed.length, patched: [patched.degree, patched.fieldOfStudy], inProfile: me.educations.length, second, invalid, withAvatar: Boolean(withAvatar), avatarAfter: after.avatarUrl, educationsAfter: after.educations.length };`,
  `data:image/png;base64,${png().toString('base64')}`)
  assert.equal(result.error, undefined, result.error)
  assert.deepEqual(result, { listed: 1, patched: [null, 'Computer Science'], inProfile: 1, second: [404, 'RESOURCE_NOT_FOUND'], invalid: [422, 'VALIDATION_FAILED', ['endYear']], withAvatar: true, avatarAfter: null, educationsAfter: 0 })
  const traffic = await b.apiTraffic()
  assert.ok(countApi(traffic, 'POST', `${ME}/educations`) >= 1 && traffic.some(r => r.method === 'DELETE' && r.path === `${ME}/avatar` && r.status === 204))
  return result
})

e2eTest('PRO-008', 'Tutor chưa hỗ trợ, không cấp role giả', 'PATCH tutor bị Profile từ chối 403 FORBIDDEN; JWT vẫn LEARNER; /me không có badge TUTOR; Become a Tutor chỉ là Demo Mode.', async b => {
  const account = await fresh('tutor')
  await uiLoginSuccess(b, account.email)
  await waitProvisioned(await browserToken(b))
  const result = await inPage(b, 'return await profile.updateMyProfile({ tutor: { experienceYears: 2 } })')
  assert.deepEqual([result.status, result.code], [403, 'FORBIDDEN'])
  assert.deepEqual(rolesOf(await browserToken(b)), ['LEARNER'])
  await b.go('/me')
  await b.waitText('0 of 2 required details', 15000)
  assert.doesNotMatch(await b.text(), /\bTUTOR\b/)
  await b.go('/become-a-tutor')
  await b.waitText('Demo Mode')
  return { tutorPatch: [result.status, result.code], roles: rolesOf(await browserToken(b)) }
})

e2eTest('PRO-009', 'Profile không truy cập được: trạng thái lỗi, không fallback', 'Chặn /api/v1/profiles/* trong trình duyệt: /me hiện lỗi + Try again, không có dữ liệu giả; bỏ chặn → Try again tải Profile thật.', async b => {
  const account = await fresh('offline')
  await setName(account, 'Offline Learner')
  await uiLoginSuccess(b, account.email)
  await b.driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: ['*/api/v1/profiles/*'] })
  await b.go('/me')
  await b.waitText('Unable to reach TutorNET', 20000)
  const text = await b.text()
  assert.doesNotMatch(text, /Offline Learner|Edit Profile/)
  assert.doesNotMatch(text, DEMO_IDENTITY)
  await b.driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: [] })
  await b.click(profile.retry)
  await b.waitText('Offline Learner', 15000)
  return { errorShown: true, recoveredAfterRetry: true }
})

e2eTest('PRO-010', 'Educations CRUD qua UI và persistence', 'Thêm education (năm hợp lệ), năm kết thúc < bắt đầu bị chặn không gọi API; sửa; reload vẫn còn; xóa có xác nhận; BE khớp từng bước.', async b => {
  const account = await fresh('education-ui')
  await setName(account, 'Education Learner')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.waitText('No education added yet.', 20000)
  await b.click(education.add)
  await b.type(education.institution, 'Da Nang University of Technology')
  await b.type(education.degree, 'BSc')
  await b.type(education.start, '2026')
  await b.type(education.end, '2020')
  await b.click(education.save)
  await b.waitText('End year cannot be before start year.')
  assert.equal(countApi(await b.apiTraffic(), 'POST', `${ME}/educations`), 0, 'invalid years are not sent')
  await b.type(education.start, '2022')
  await b.type(education.end, '2026')
  await b.type(education.description, 'Robotics club')
  await b.click(education.save)
  await b.waitText('Education added.')
  await b.waitText('2022 – 2026')
  let token = await browserToken(b)
  let list = (await api(`${ME}/educations`, undefined, { method: 'GET', headers: { Authorization: `Bearer ${token}` } })).data
  assert.equal(list.length, 1)
  assert.deepEqual([list[0].institutionName, list[0].degree, list[0].startYear, list[0].endYear, list[0].description], ['Da Nang University of Technology', 'BSc', 2022, 2026, 'Robotics club'])
  await b.driver.navigate().refresh()
  await b.waitText('Robotics club', 20000)
  await b.click(education.edit('Da Nang University of Technology'))
  await b.setValue(education.degree, '') // clear through an input event, as React expects
  await b.type(education.field, 'Computer Science')
  await b.click(education.save)
  await b.waitText('Education updated.')
  await b.waitText('Computer Science')
  list = (await api(`${ME}/educations`, undefined, { method: 'GET', headers: { Authorization: `Bearer ${token}` } })).data
  assert.deepEqual([list[0].degree, list[0].fieldOfStudy], [null, 'Computer Science'])
  await b.click(education.remove('Da Nang University of Technology'))
  await b.click(profile.confirm('Delete'))
  await b.waitText('Education removed.')
  await b.waitText('No education added yet.')
  await b.driver.navigate().refresh()
  await b.waitText('No education added yet.', 20000)
  token = await browserToken(b)
  assert.equal((await getMe(token)).data.educations.length, 0)
  const traffic = await b.apiTraffic()
  return { posts: countApi(traffic, 'POST', `${ME}/educations`), afterDelete: 0, patched: ['degree=null', 'fieldOfStudy=Computer Science'] }
})

e2eTest('PRO-011', 'Remove photo qua UI', 'Profile có avatar: My Profile hiển thị ảnh; Remove photo → xác nhận → DELETE 204, về initials; reload vẫn không có ảnh; BE avatarUrl null.', async b => {
  const account = await fresh('remove-photo')
  await setName(account, 'Photo Learner')
  await putAvatar(account)
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await waitAvatarLoaded(b, 'Photo Learner')
  await b.click(profile.removePhoto)
  await b.click(profile.confirm('Remove photo'))
  await b.waitText('Photo removed.')
  await b.driver.wait(async () => (await avatarImage(b, 'Photo Learner')).length === 0, 10000, 'avatar still rendered')
  assert.equal((await b.driver.findElements(profile.removePhoto)).length, 0)
  await b.driver.navigate().refresh()
  await b.waitText('Photo Learner', 20000)
  assert.equal((await avatarImage(b, 'Photo Learner')).length, 0)
  const traffic = await b.apiTraffic()
  assert.ok(traffic.some(r => r.method === 'DELETE' && r.path === `${ME}/avatar` && r.status === 204))
  assert.equal((await getMe(await browserToken(b))).data.avatarUrl, null)
  return { deleteStatus: 204, avatarUrl: null }
})

e2eTest('PRO-012', 'Link avatar không tải được: lấy link mới, rồi fallback initials', 'Chặn host lưu trữ của chính signed URL (lấy từ link BE ký, không hardcode): ảnh lỗi → FE gọi lại link avatar 1 lần → vẫn lỗi → hiện initials; bỏ chặn + reload → ảnh hiển thị lại.', async b => {
  const account = await fresh('avatar-expiry')
  await setName(account, 'Expiry Learner')
  await putAvatar(account)
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  const image = await waitAvatarLoaded(b, 'Expiry Learner')
  const storageOrigin = new URL(await image.getAttribute('src')).origin
  await b.driver.sendDevToolsCommand('Network.setCacheDisabled', { cacheDisabled: true })
  await b.driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: [`${storageOrigin}/*`] })
  const before = avatarLinkCalls(await b.apiTraffic()).length
  await b.driver.navigate().refresh()
  await b.waitText('Expiry Learner', 20000)
  await b.driver.wait(async () => avatarLinkCalls(await b.apiTraffic()).length - before >= 2, 15000, 'no fresh avatar link was requested after the image failed')
  await b.driver.wait(async () => (await avatarImage(b, 'Expiry Learner')).length === 0, 15000, 'broken image was not replaced by initials')
  await b.el(By.xpath("//main//span[normalize-space()='EL']"))
  const linkCalls = avatarLinkCalls(await b.apiTraffic()).length - before
  await b.driver.sendDevToolsCommand('Network.setBlockedURLs', { urls: [] })
  await b.driver.navigate().refresh()
  await waitAvatarLoaded(b, 'Expiry Learner')
  return { linkRequestsAfterFailure: linkCalls, fallback: 'initials', recovered: true }
})

e2eTest('PRO-013', 'Email từ Identity và isolation qua UI', 'A: /me hiện email của A (GET /users/me), thêm education; logout; B cùng tab: email của B, không thấy email/education/tên của A.', async b => {
  const [a, other] = [await fresh('email-a'), await fresh('email-b')]
  await setName(a, 'Email Learner A')
  await uiLoginSuccess(b, a.email)
  await b.go('/me')
  await b.waitText(a.email, 20000)
  await b.waitText('No education added yet.', 20000)
  await b.click(education.add)
  await b.type(education.institution, 'School of Learner A')
  await b.click(education.save)
  await b.waitText('Education added.')
  await b.click(header.me)
  await b.click(header.logout)
  await b.waitPath('/login')
  await uiLoginSuccess(b, other.email)
  await b.click(header.me)
  await b.click(header.myProfile)
  await b.waitPath('/me')
  await b.waitText(other.email, 20000)
  await b.waitText('No education added yet.', 20000)
  const text = await b.text()
  for (const leaked of [a.email, 'School of Learner A', 'Email Learner A']) assert.ok(!text.includes(leaked), `account B sees ${leaked}`)
  const traffic = await b.apiTraffic()
  assert.ok(traffic.filter(r => r.method === 'GET' && r.path === '/api/v1/users/me' && r.status === 200).length >= 2)
  return { emailSource: 'GET /api/v1/users/me', accountBSeesA: false }
})

const invalid = async (b, id) => (await b.driver.findElement(By.id(id))).getAttribute('aria-invalid')

e2eTest('PRO-014', 'Education: BVA năm qua UI', 'Start 0 / 10000 / "1e" → lỗi inline, không POST; end < start → lỗi inline ở End year; Start 1 – End 5 được contract chấp nhận và lưu (BACKEND_CONTRACT_GAP); Start = End = 9999 lưu được.', async b => {
  const account = await fresh('education-bva')
  await setName(account, 'Year Learner')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.waitText('No education added yet.', 20000)
  await b.click(education.add)
  await b.type(education.institution, 'Boundary School')
  const rejected = []
  for (const [start, end] of [['0', ''], ['10000', ''], ['1e', '']]) {
    await b.type(education.start, start)
    await b.type(education.end, end)
    await b.click(education.save)
    await b.waitText('Start year must be a whole number from 1 to 9999.')
    assert.equal(await invalid(b, 'education-start'), 'true')
    rejected.push(start)
  }
  await b.type(education.start, '2023')
  await b.type(education.end, '2022')
  await b.click(education.save)
  await b.waitText('End year cannot be before start year.')
  assert.equal(await invalid(b, 'education-end'), 'true')
  assert.equal(countApi(await b.apiTraffic(), 'POST', `${ME}/educations`), 0, 'invalid years are never sent')
  await b.type(education.start, '1')
  await b.type(education.end, '5')
  await b.driver.wait(async () => (await invalid(b, 'education-end')) === 'false', 5000, 'error did not clear after correcting the input')
  await b.click(education.save)
  await b.waitText('Education added.')
  await b.waitText('1 – 5')
  await b.click(education.add)
  await b.type(education.institution, 'Max Year School')
  await b.type(education.start, '9999')
  await b.type(education.end, '9999')
  await b.click(education.save)
  await b.waitText('Education added.')
  const list = (await api(`${ME}/educations`, undefined, { method: 'GET', headers: { Authorization: `Bearer ${await browserToken(b)}` } })).data
  const years = list.map(item => [item.institutionName, item.startYear, item.endYear]).sort()
  assert.deepEqual(years, [['Boundary School', 1, 5], ['Max Year School', 9999, 9999]])
  return { rejectedStartYears: rejected, rejectedRange: '2023 → 2022', storedByContract: years }
})

e2eTest('PRO-015', 'Personal Information: BVA tên/bio qua UI', 'Tên 151 ký tự → lỗi inline, không PATCH; tên 150 emoji (300 UTF-16) lưu được và giữ sau reload; bio 501 → lỗi inline; bio chỉ khoảng trắng gửi null.', async b => {
  const account = await fresh('personal-bva')
  await uiLoginSuccess(b, account.email)
  await b.go('/me')
  await b.click(profile.edit)
  await b.setValue(profile.name, 'n'.repeat(151))
  await b.click(profile.save)
  await b.waitText('Full name can be at most 150 characters.')
  assert.equal(await invalid(b, 'profile-name'), 'true')
  await b.driver.executeScript(`const el = document.getElementById('profile-bio'); Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set.call(el, 'b'.repeat(501)); el.dispatchEvent(new Event('input', { bubbles: true }))`)
  await b.waitText('About me can be at most 500 characters.')
  assert.equal(countApi(await b.apiTraffic(), 'PATCH', ME), 0)
  const name = '😀'.repeat(150)
  await b.setValue(profile.name, name)
  await b.driver.executeScript(`const el = document.getElementById('profile-bio'); Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set.call(el, '   '); el.dispatchEvent(new Event('input', { bubbles: true }))`)
  await b.click(profile.save)
  await b.waitText('Profile updated.')
  await b.driver.navigate().refresh()
  await b.waitText('😀😀😀', 20000)
  const me = (await getMe(await browserToken(b))).data
  assert.equal([...me.fullName].length, 150); assert.equal(me.bio, null)
  return { rejected: ['name 151', 'bio 501'], storedNameCodePoints: [...me.fullName].length, bio: me.bio }
})

e2eTest('PRO-016', 'Avatar: kiểm tra phía FE theo FileValidation', 'File rỗng .png và PNG mang đuôi .jpg → lỗi inline, không PUT; PNG hợp lệ → upload 200.', async b => {
  const account = await fresh('avatar-bva')
  await setName(account, 'Avatar Rules Learner')
  const EMPTY = resolve(RUN_DIR, 'profile-empty.png')
  const PNG_AS_JPG = resolve(RUN_DIR, 'profile-png-as.jpg')
  writeFileSync(EMPTY, Buffer.alloc(0)); writeFileSync(PNG_AS_JPG, png())
  await uiLoginSuccess(b, account.email)
  await b.go('/learn/complete-profile?next=profile')
  const locationId = await firstLocationId(b)
  await attach(b, 'learnerAvatar', EMPTY)
  await b.waitText('Please choose a JPG or PNG image up to 5 MB.')
  await attach(b, 'learnerAvatar', PNG_AS_JPG)
  await b.waitText('saved with a different extension')
  assert.equal(await invalid(b, 'learnerAvatar'), 'true')
  await attach(b, 'learnerAvatar', AVATAR)
  await b.driver.wait(async () => (await invalid(b, 'learnerAvatar')) === null, 10000, 'valid PNG still marked invalid')
  await selectOption(b, 'grade', '9')
  await selectOption(b, 'location', locationId)
  await b.click(profile.finish)
  await b.waitPath('/me', 20000)
  const puts = (await b.apiTraffic()).filter(r => r.method === 'PUT' && r.path === `${ME}/avatar`)
  assert.deepEqual(puts.map(r => r.status), [200], 'only the valid PNG was uploaded')
  return { rejected: ['empty .png', 'PNG as .jpg'], uploads: puts.map(r => r.status) }
})

e2eTest('PRO-017', 'Completion nhất quán giữa các màn hình', 'Chỉ có tên (onboardingStatus COMPLETED, learner null): /me, Home sidebar và Dashboard cùng hiện "Incomplete — add: Current grade" / "1 of 2", không có "Profile completed" hay %; hoàn tất lớp (Location để trống, optional) → "Complete — visible to tutors" / "2 of 2" ở mọi nơi; BE: missingFields [], visibility PUBLIC, location null.', async b => {
  const account = await fresh('completion')
  await setName(account, 'Completion Learner')
  await uiLoginSuccess(b, account.email)
  const token = await browserToken(b)
  const before = (await getMe(token)).data
  assert.deepEqual([before.onboardingStatus, before.learner], ['COMPLETED', null])
  const states = {}
  for (const [label, path] of [['me', '/me'], ['home', '/']]) {
    await b.go(path)
    await b.waitText('1 of 2 required details', 20000)
    const text = await b.text()
    assert.ok(text.includes('Incomplete — add: Current grade'), `${label}: missing field named`)
    assert.doesNotMatch(text, /Profile completed|Profile pending|% complete|Complete — /, `${label}: no contradictory completion label`)
    states[label] = 'Incomplete — add: Current grade (1 of 2)'
  }
  await b.go('/me')
  await b.waitText('Full name — added', 20000)
  await b.waitText('Current grade — missing')
  await b.go('/learn/complete-profile?next=profile')
  await firstLocationId(b)
  assert.equal(await (await b.driver.findElement(By.id('location'))).getAttribute('required'), null, 'location is optional')
  await selectOption(b, 'grade', '9')
  await b.click(profile.finish)
  await b.waitPath('/me', 20000)
  await b.waitText('2 of 2 required details', 20000)
  await b.waitText('Complete — visible to tutors')
  await b.waitText('Current grade — added')
  await b.go('/')
  await b.waitText('2 of 2 required details', 20000)
  assert.ok((await b.text()).includes('Complete — visible to tutors'))
  const after = (await getMe(token)).data
  assert.deepEqual([after.learner.missingFields, after.learner.visibility, after.location], [[], 'PUBLIC', null])
  return { before: states, after: 'Complete — visible to tutors (2 of 2)', backend: { onboardingStatus: after.onboardingStatus, missingFields: [], visibility: 'PUBLIC', location: null } }
})

