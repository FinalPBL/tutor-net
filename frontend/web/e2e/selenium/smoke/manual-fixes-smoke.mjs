// One-off browser smoke for FIX-01…FIX-06 (not part of the regression suite).
//   node e2e/selenium/smoke/manual-fixes-smoke.mjs <admin email> <learner email> <tutor email>
// Creates a request with a fee, sends an offer as the tutor and accepts it as the learner, and
// uploads a test photo for the learner. The learner's own photo is backed up first and restored at
// the end (or the test photo removed if there was none), so a run never replaces a real avatar. Needs Identity, Profile, Skill, Marketplace, edge, Vite.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Buffer } from 'node:buffer'
import { E2E_PASSWORD } from '../config.js'

const BASE = 'http://localhost:5173'
const [ADMIN, LEARNER, TUTOR] = process.argv.slice(2)
const stamp = Date.now().toString(36)
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const dir = mkdtempSync(join(tmpdir(), 'fixes-smoke-'))
const photo = join(dir, 'photo.png')
writeFileSync(photo, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64'))
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1366,900', `--user-data-dir=${join(dir, 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const path = async () => new URL(await driver.getCurrentUrl()).pathname
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 20000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const find = async (xpath, timeout = 15000) => driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], timeout, xpath)
const click = async xpath => { const element = await find(xpath); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', element); await element.click() }
async function signIn(email) {
  await driver.get(`${BASE}/login`)
  await driver.executeScript('localStorage.clear(); sessionStorage.clear()')
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => (await path()) !== '/login', 30000, `signed in as ${email}`)
}
// Learner avatar backup/restore through the same Profile API as the app.
async function apiSession(email) {
  const response = await fetch(`${BASE}/api/v1/auth/login`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ email, password: E2E_PASSWORD }) })
  if (!response.ok) throw new Error(`login ${email}: ${response.status}`)
  return { authorization: `Bearer ${(await response.json()).accessToken}` }
}
async function backupAvatar(email) {
  const headers = await apiSession(email)
  const me = await (await fetch(`${BASE}/api/v1/profiles/me`, { headers })).json()
  if (!me.avatarUrl) return { email, image: null }
  const { url } = await (await fetch(`${BASE}${me.avatarUrl}`, { headers })).json()
  const image = await fetch(url)
  if (!image.ok) throw new Error(`avatar backup: ${image.status}`)
  return { email, image: new Blob([await image.arrayBuffer()], { type: image.headers.get('content-type') ?? 'image/png' }) }
}
async function restoreAvatar(backup) {
  const headers = await apiSession(backup.email)
  if (!backup.image) {
    const removed = await fetch(`${BASE}/api/v1/profiles/me/avatar`, { method: 'DELETE', headers })
    return `test photo removed (${removed.status})`
  }
  const form = new FormData()
  form.append('file', backup.image, backup.image.type === 'image/jpeg' ? 'avatar.jpg' : 'avatar.png')
  const restored = await fetch(`${BASE}/api/v1/profiles/me/avatar`, { method: 'PUT', headers, body: form })
  return `original photo restored (${restored.status}, ${backup.image.size} bytes)`
}
const avatarBackup = await backupAvatar(LEARNER)
try {
  // FIX-06 — admin workspace only.
  await signIn(ADMIN)
  await driver.wait(async () => (await path()).startsWith('/admin'), 10000, 'admin lands on /admin')
  log('admin sign-in lands on', await path())
  for (const route of ['/', '/my-requests', '/find-requests', '/me', '/network', '/my-learning', '/my-teaching']) {
    await driver.get(`${BASE}${route}`)
    await driver.wait(async () => (await path()).startsWith('/admin'), 10000, `${route} → /admin`)
  }
  await driver.navigate().refresh()
  await driver.wait(async () => (await path()).startsWith('/admin'), 10000)
  if ((await driver.findElements(By.css('[aria-label="Me"]'))).length) throw new Error('user navbar shown to admin')
  log('learner/tutor routes redirect to /admin; refresh keeps the admin workspace; no user navbar')
  await click("//button[@aria-label='Admin account']")
  await click("//button[@role='menuitem' and normalize-space()='Account information']")
  await waitText(ADMIN)
  await click("//dialog[@open]//button[normalize-space()='Close']")
  await click("//button[@aria-label='Admin account']")
  await click("//button[@role='menuitem' and normalize-space()='Sign out']")
  await driver.wait(async () => (await path()) === '/login', 10000)
  log('admin account menu: account information, sign out')

  // Learner: /admin refused; profile photo (FIX-01); request with a fee (FIX-02).
  await signIn(LEARNER)
  if ((await path()).startsWith('/admin')) throw new Error('learner sent to admin')
  await driver.get(`${BASE}/admin`)
  await waitText('Admin access required')
  log('learner refused /admin')
  await driver.get(`${BASE}/me`)
  await find("//button[@aria-label='Change profile photo']", 20000)
  await driver.findElement(By.css('input[type="file"][accept="image/png,image/jpeg"]')).sendKeys(photo)
  await waitText('Profile photo updated.')
  await driver.wait(async () => (await driver.findElements(By.css('[aria-label="Me"] img'))).length > 0, 15000, 'navbar photo')
  log('photo uploaded from the camera button; navbar shows it')
  await driver.get(`${BASE}/`)
  await driver.wait(async () => (await driver.findElements(By.css('aside[data-layout-slot="left"] img'))).length > 0, 15000, 'sidebar photo')
  log('home sidebar shows the same photo')

  const title = `Fee smoke ${stamp}`
  await driver.get(`${BASE}/my-requests`)
  await click("//button[normalize-space()='Create Request']")
  await driver.wait(async () => (await driver.findElements(By.css('#request-subject option'))).length > 1 && (await driver.findElements(By.css('#request-grade option'))).length > 1, 20000, 'catalog')
  const pick = async id => { const options = await driver.findElements(By.css(`#${id} option`)); await options[1].click() }
  await pick('request-subject'); await pick('request-grade')
  await driver.findElement(By.id('request-title')).sendKeys(title)
  await driver.findElement(By.id('request-fee')).sendKeys('200000')
  await driver.findElement(By.css('#request-fee-unit option[value="SESSION"]')).click()
  await click("//dialog[@open]//button[normalize-space()='Mon']")
  await click("//dialog[@open]//button[normalize-space()='Evening']")
  await driver.findElement(By.id('request-description')).sendKeys('Smoke request with a tuition fee.')
  const submit = await find("//dialog[@open]//button[@type='submit']")
  const inView = await driver.executeScript('const r = arguments[0].getBoundingClientRect(); return r.top >= 0 && r.bottom <= window.innerHeight', submit)
  if (!inView) throw new Error('submit button not visible without scrolling')
  await submit.click()
  // Titles may be re-cased for display; the stamp identifies the request.
  const card = `//article[.//button[contains(., '${stamp}')]]`
  await find(card, 20000)
  await driver.wait(async () => (await (await find(card)).getText()).includes('200,000 VND / session'), 15000, 'fee on card')
  await driver.wait(async () => (await (await find(card)).getText()).includes('No applications yet'), 15000, 'no applications')
  log('request created with a tuition fee; submit visible without scrolling; card shows fee and "No applications yet"')
  await click(`${card}//button[normalize-space()='Edit Request']`)
  const fee = await find("//dialog[@open]//input[@id='request-fee']")
  await driver.wait(async () => (await fee.getAttribute('value')) === '200000', 10000, 'fee prefilled')
  await driver.executeScript('arguments[0].select()', fee)
  await fee.sendKeys('250000')
  await click("//dialog[@open]//button[@type='submit']")
  await driver.wait(async () => (await (await find(card)).getText()).includes('250,000 VND / session'), 15000, 'edited fee on card')
  log('Edit Request prefills the fee and saves 250,000 VND / session')

  // Tutor: offer on that request.
  await signIn(TUTOR)
  await driver.get(`${BASE}/find-requests`)
  await click(`//button[contains(., '${stamp}')]`)
  await driver.wait(async () => /\/opportunity\/[0-9a-f-]{36}$/.test(await path()), 15000, 'detail')
  await waitText('250,000 VND / session')
  await driver.findElement(By.css('textarea')).sendKeys('I can help with this.')
  await click("//button[normalize-space()='Send offer']")
  await waitText('Your offer was sent')
  log('tutor sees the fee on the request detail and sends an offer')
  await driver.get(`${BASE}/admin`)
  await waitText('Admin access required')
  log('tutor refused /admin')

  // Learner: pending count (FIX-03), accept with match message (FIX-04).
  await signIn(LEARNER)
  await driver.get(`${BASE}/my-requests`)
  await driver.wait(async () => (await (await find(card)).getText()).includes('1 offer awaits your reply'), 20000, 'pending badge')
  const apps = `${card}//*[@aria-label='Tutor Applications']`
  await driver.wait(async () => (await (await find(apps)).getText()).includes('1 awaiting reply'), 15000, 'awaiting reply')
  if ((await driver.findElements(By.xpath(`${card}//li[@data-offer-id]`))).length) throw new Error('applicants listed on the card')
  log('one line:', (await (await find(apps)).getText()).replace(/\n/g, ' '))
  await click("//button[@role='tab' and starts-with(normalize-space(), 'Awaiting Reply')]")
  await find(card)
  log('Awaiting Reply filter keeps the request', await (await find("//button[@role='tab' and starts-with(normalize-space(), 'Awaiting Reply')]")).getText())
  await click(`${apps}//button[starts-with(normalize-space(), 'Tutor Applications (1)')]`)
  await driver.wait(async () => (await driver.getCurrentUrl()).endsWith('#tutor-offers'), 10000, 'deep link')
  await find("//section[@id='tutor-offers']//li[@data-offer-id]")
  log('Tutor Applications opens the request offers', new URL(await driver.getCurrentUrl()).hash)
  await click("//li[@data-offer-id]//button[normalize-space()='Accept']")
  await click("//dialog[@open]//button[normalize-space()='Accept offer']")
  await waitText('You are matched with')
  log('accepted; match message', (await body()).match(/You are matched with[^.]*/)?.[0])
  // FIX-10: one Matched card (tutor, date, offer message) and the folded Application History.
  const matchedCard = await find("//section[@data-matched-card]", 20000)
  await driver.wait(async () => /matched \d/.test(await matchedCard.getText()) && (await matchedCard.getText()).includes('I can help with this.'), 15000, 'matched card details')
  if ((await driver.findElements(By.xpath("//section[@aria-label='Tutor offers']//button[normalize-space()='Accept']"))).length) throw new Error('accept buttons still shown')
  await find("//details[@data-application-history]/summary[contains(., 'Application History (1)')]")
  log('matched card:', (await matchedCard.getText()).split('\n').slice(0, 4).join(' | '))
  await click("//section[@data-matched-card]//a[normalize-space()='Go to My Learning']")
  await driver.wait(async () => (await path()) === '/my-learning', 10000, 'my learning')
  const focused = await find("//article[contains(@class, 'ring-2')]", 15000)
  await driver.wait(async () => (await focused.getText()).includes(stamp), 15000, 'linked request in details')
  log('Go to My Learning opens the tutor with the match details', (await focused.getText()).split('\n').slice(0, 2).join(' | '))
  await driver.get(`${BASE}/my-requests`)
  await driver.wait(async () => /closed/i.test(await (await find(card)).getText()), 15000, "closed")
  await driver.wait(async () => (await (await find(card)).getText()).includes('Successfully matched'), 15000, 'matched block')
  const matched = await find(`${card}//*[@data-matched-tutor]`)
  await driver.wait(async () => !(await matched.getText()).includes('Loading…'), 15000, 'matched tutor name')
  log('card shows', (await matched.getText()).replace(/\n/g, ' | '))
  const relationships = await (await find("//*[@aria-label='Learning relationships']")).getText()
  if (!/\d+ tutors? · \d+ match/.test(relationships) || !relationships.includes('View All')) throw new Error(`relationships: ${relationships}`)
  const people = await driver.executeScript("return [...document.querySelectorAll('[aria-label=\"Learning relationships\"] [data-person-id]')].map(li => li.dataset.personId)")
  if (new Set(people).size !== people.length) throw new Error('a tutor is listed twice')
  log('sidebar overview', relationships.split('\n').slice(2, 3).join(''))
  const badges = await driver.executeScript("return ['Messaging', 'Notifications'].map(label => document.querySelector(`[aria-label=\"${label}\"]`)?.textContent ?? 'missing')")
  if (badges.some(text => /\d|missing/.test(text))) throw new Error(`navbar badges: ${badges}`)
  log('navbar Messaging and Notifications without counts')
  await click("//*[@aria-label='Learning relationships']//a[normalize-space()='View All']")
  await driver.wait(async () => (await path()) === '/my-learning', 10000, 'view all')
  const rows = await driver.executeScript("return [...document.querySelectorAll('article [data-person-id]')].map(el => el.dataset.personId)")
  if (!rows.length || new Set(rows).size !== rows.length) throw new Error(`my learning rows ${rows}`)
  log('View All → My Learning, one card per tutor', `${rows.length} tutors`)

  // Tutor: My learners on My Profile.
  await signIn(TUTOR)
  await driver.get(`${BASE}/my-applications`)
  await click(`//article[.//*[contains(., '${stamp}')]]//a[normalize-space()='Go to My Teaching']`)
  await driver.wait(async () => (await path()) === '/my-teaching', 10000, 'my teaching')
  await find("//article[contains(@class, 'ring-2')]", 15000)
  log('Your Applications: accepted offer → Go to My Teaching')
  if (!(await driver.findElements(By.css('[aria-label="My Teaching"]'))).length) throw new Error('My Teaching missing from navbar')
  await driver.get(`${BASE}/my-learning`)
  await driver.wait(async () => (await path()) !== '/my-learning', 10000, 'tutor mode leaves /my-learning')
  log('tutor mode is redirected away from /my-learning', await path())
  await driver.get(`${BASE}/me`)
  const learners = await (await find("//*[@aria-label='Learning relationships']", 20000)).getText()
  if (!learners.includes('My learners')) throw new Error('tutor relationships missing')
  log('tutor sees "My learners" on My Profile')
  if ((await driver.getTitle()) !== 'TutorNET') throw new Error(`title ${await driver.getTitle()}`)
  log('tab title', await driver.getTitle())
  const icon = await driver.executeScript('const link = document.querySelector(\'link[rel="icon"]\'); return link && fetch(link.href).then(r => `${r.status} ${r.headers.get("content-type")}`)')
  if (!String(icon).startsWith('200 image/')) throw new Error(`favicon ${icon}`)
  log('favicon', icon)
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  await driver.takeScreenshot().then(png => writeFileSync(join(dir, 'failure.png'), png, 'base64'))
  console.log('screenshot:', join(dir, 'failure.png'))
  process.exitCode = 1
} finally {
  await driver.quit()
  console.log('learner avatar:', await restoreAvatar(avatarBackup).catch(error => `NOT restored: ${error.message}`))
}
