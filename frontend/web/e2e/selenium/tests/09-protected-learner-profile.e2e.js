import assert from 'node:assert/strict'
import { writeFileSync, mkdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { deflateSync } from 'node:zlib'
import { By } from 'selenium-webdriver'
import { e2eTest } from '../helpers/harness.js'
import { api } from '../helpers/backend.js'
import { uiLoginSuccess } from '../helpers/flows.js'
import { PROTECTED_INPUT, RUN_DIR, readProtectedAccount } from '../config.js'
import { education, profile } from '../pages/locators.js'

const ME = '/api/v1/profiles/me'
const EDUCATIONS = `${ME}/educations`

function png() {
  const table = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0 })
  const crc = bytes => { let x = 0xffffffff; for (const value of bytes) x = table[(x ^ value) & 255] ^ (x >>> 8); return (x ^ 0xffffffff) >>> 0 }
  const chunk = (type, data) => { const len = Buffer.alloc(4); len.writeUInt32BE(data.length); const body = Buffer.concat([Buffer.from(type), data]); const sum = Buffer.alloc(4); sum.writeUInt32BE(crc(body)); return Buffer.concat([len, body, sum]) }
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(2, 0); ihdr.writeUInt32BE(2, 4); ihdr[8] = 8; ihdr[9] = 2
  const row = Buffer.from([0, 200, 40, 60, 200, 40, 60])
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', deflateSync(Buffer.concat([row, row]))), chunk('IEND', Buffer.alloc(0))])
}

mkdirSync(RUN_DIR, { recursive: true })
const AVATAR = resolve(RUN_DIR, 'protected-learner-avatar.png')
writeFileSync(AVATAR, png())

const browserToken = b => b.storage('access_token')
const selectOption = async (b, id, value) => await (await b.el(By.css(`#${id} option[value="${value}"]`))).click()
const firstLocationId = async b => {
  const select = await b.el(By.css('#location'))
  await b.driver.wait(async () => (await select.findElements(By.css('option'))).length > 1, 10000, 'locations did not load')
  return (await select.findElements(By.css('option')))[1].getAttribute('value')
}
const attach = async (b, id, path) => {
  const input = await b.driver.findElement(By.id(id))
  await b.driver.executeScript('arguments[0].classList.remove("hidden")', input)
  await input.sendKeys(path)
}
const profileRead = async token => (await api(ME, undefined, { method: 'GET', headers: { Authorization: `Bearer ${token}` } })).data

if (PROTECTED_INPUT && process.env.E2E_PROFILE_EXTENDED === 'true') {
  e2eTest('PRO-LOCAL-003', 'Existing learner Profile details, avatar and education persistence', 'The existing verified learner uses real Profile APIs and storage through the UI; changed learner fields, avatar metadata and education survive reload.', async b => {
    const account = await readProtectedAccount()
    await uiLoginSuccess(b, account.email, account.password)
    await b.go('/learn/complete-profile?next=profile')
    const locationId = await firstLocationId(b)
    await selectOption(b, 'grade', '9')
    await selectOption(b, 'location', locationId)
    await attach(b, 'learnerAvatar', AVATAR)
    await b.click(profile.finish)
    await b.waitPath('/me', 20000)
    await b.waitText('Grade 9', 15000)

    const image = await b.driver.wait(async () => (await b.driver.findElements(By.css('main img[alt$="profile photo"]')))[0], 15000, 'avatar image not rendered')
    await b.driver.wait(async () => b.driver.executeScript('return arguments[0].complete && arguments[0].naturalWidth > 0', image), 10000, 'avatar image did not load')
    const token = await browserToken(b)
    const afterLearnerSave = await profileRead(token)
    assert.equal(afterLearnerSave.learner.currentGrade, 'Grade 9')
    assert.equal(afterLearnerSave.location.id, locationId)
    assert.match(afterLearnerSave.avatarUrl, /^\/api\/v1\/profiles\/[0-9a-f-]{36}\/avatar$/)

    await b.go('/me')
    await b.waitText('Education', 15000)
    await b.click(education.add)
    await b.type(education.institution, 'Local learner education')
    await b.type(education.degree, 'BSc')
    await b.type(education.start, '2022')
    await b.type(education.end, '2026')
    await b.type(education.description, 'Local persistence check')
    await b.click(education.save)
    await b.waitText('Education added.', 15000)
    await b.driver.navigate().refresh()
    await b.waitText('Local learner education', 15000)
    const afterEducation = await profileRead(token)
    assert.equal(afterEducation.educations.length, 1)
    assert.equal(afterEducation.educations[0].institutionName, 'Local learner education')
    assert.equal(afterEducation.educations[0].description, 'Local persistence check')

    const traffic = await b.apiTraffic()
    assert.ok(traffic.some(r => r.method === 'PATCH' && r.path === ME && r.status === 200), 'learner PATCH 200')
    assert.ok(traffic.some(r => r.method === 'PUT' && r.path === `${ME}/avatar` && r.status === 200), 'avatar PUT 200')
    assert.ok(traffic.some(r => r.method === 'POST' && r.path === EDUCATIONS && r.status === 201), 'education POST 201')
    return { learnerPatch: 200, avatarPut: 200, educationPost: 201, gradePersisted: true, locationPersisted: true, avatarMetadataPersisted: true, educationReload: true, requests: traffic.filter(r => [ME, `${ME}/avatar`, EDUCATIONS].includes(r.path)) }
  })
}
