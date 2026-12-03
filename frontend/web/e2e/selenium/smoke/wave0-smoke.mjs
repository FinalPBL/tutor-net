// One-off browser smoke for Wave 0 (FIX-13, fake-data removal, legacy routes, outstanding checks).
//   node e2e/selenium/smoke/wave0-smoke.mjs <LEARNER+TUTOR test email> <test email that has an avatar>
// Read-only against the local stack: changes no data, roles or photos. The LEARNER+TUTOR account is
// left in Learner mode. Safari is tried for the avatar check and skipped if WebDriver is not enabled.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { E2E_PASSWORD, unusableJwt } from '../config.js'

const BASE = 'http://localhost:5173'
const [DUAL, AVATAR] = process.argv.slice(2)
if (!DUAL || !AVATAR) throw new Error('usage: wave0-smoke.mjs <LEARNER+TUTOR email> <avatar email>')
const SAMPLE = /Mai Tran|Lan Pham|Vinh Tan|Thu Le|Minh Nguyen|Ba Khang|Demo Mode|sample tutors|mutual connections/
const results = []
const log = (step, value = '') => { results.push(step); console.log(`✓ ${step}${value ? ` — ${value}` : ''}`) }
const assert = (value, message) => { if (!value) throw new Error(message) }

function chromeDriver() {
  const dir = mkdtempSync(join(tmpdir(), 'wave0-smoke-'))
  const options = new chrome.Options().addArguments('--headless=new', '--window-size=1366,900', `--user-data-dir=${join(dir, 'profile')}`)
  return new Builder().forBrowser('chrome').setChromeOptions(options).build()
}
function helpers(driver) {
  const path = async () => new URL(await driver.getCurrentUrl()).pathname
  const body = () => driver.findElement(By.css('body')).getText()
  const waitText = (value, timeout = 20000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
  const waitPath = (value, timeout = 20000) => driver.wait(async () => (await path()) === value, timeout, `path ${value}`)
  const find = async (xpath, timeout = 15000) => driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], timeout, xpath)
  const click = async xpath => { const element = await find(xpath); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', element); await element.click() }
  async function signIn(email) {
    await driver.get(`${BASE}/login`)
    await driver.executeScript('localStorage.removeItem("access_token"); localStorage.removeItem("refresh_token"); sessionStorage.clear()')
    await driver.get(`${BASE}/login`)
    await driver.findElement(By.id('identifier')).sendKeys(email)
    await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
    await driver.findElement(By.css('button[type="submit"]')).click()
    await driver.wait(async () => (await path()) !== '/login', 30000, `signed in as ${email}`)
  }
  const api = (url, init = {}) => driver.executeAsyncScript(`const done = arguments[arguments.length - 1];
    fetch(arguments[0], { ...arguments[1], headers: { authorization: 'Bearer ' + localStorage.getItem('access_token') } })
      .then(async r => done({ status: r.status, body: r.headers.get('content-type')?.includes('json') ? await r.json() : null }), e => done({ status: 0, error: String(e) }))`, url, init)
  return { path, body, waitText, waitPath, find, click, signIn, api }
}

// Avatar is shown, decoded and not the initials fallback.
async function avatarLoaded(driver, h) {
  await h.waitPath('/me')
  return driver.wait(async () => driver.executeScript(`return [...document.querySelectorAll('main img')].some(img => img.complete && img.naturalWidth > 0 && /avatar|profile|photo/i.test(img.alt + img.className + img.src))`), 20000, 'avatar image loaded')
}

const driver = await chromeDriver()
const h = helpers(driver)
try {
  // ---- FIX-13: role filtering with a LEARNER+TUTOR account ----
  await h.signIn(DUAL)
  await driver.executeScript('localStorage.removeItem("tutornet.account-mode.v1")')
  const me = await h.api('/api/v1/profiles/me')
  const myName = me.body?.fullName ?? null
  const rel = await h.api('/api/v1/learning-relationships/mine')
  const sub = await driver.executeScript('return JSON.parse(atob(localStorage.getItem("access_token").split(".")[1].replace(/-/g,"+").replace(/_/g,"/"))).sub')
  const asLearner = rel.body.filter(r => r.learnerUserId === sub).length
  const asTutor = rel.body.filter(r => r.tutorUserId === sub).length
  log('API relationships for the account', `${rel.body.length} total: ${asLearner} as learner, ${asTutor} as tutor`)
  await driver.get(`${BASE}/my-learning`)
  await h.waitPath('/my-learning')
  await driver.sleep(1500)
  const learning = await h.body()
  if (asLearner === 0) assert(learning.includes('No tutors yet'), 'My Learning should be empty for this account')
  assert(!myName || !learning.split('My Learning')[1]?.includes(myName), 'My Learning must not list the user as their own tutor')
  log('My Learning shows only learner-side matches', asLearner === 0 ? 'empty state, own name absent' : `${asLearner} matches`)
  await h.click('//button[@aria-label="Me"]')
  await h.click('//div[@aria-label="Switch mode"]//button[contains(., "Tutor Mode")]')
  await driver.get(`${BASE}/my-teaching`)
  await h.waitPath('/my-teaching')
  await driver.sleep(1500)
  const teaching = await h.body()
  const cards = await driver.findElements(By.css('[id^="person-"]'))
  const ids = await Promise.all(cards.map(card => card.getAttribute('id')))
  assert(!ids.includes(`person-${sub}`), 'My Teaching must not list the user as their own learner')
  if (asTutor > 0) assert(teaching.includes(`${asTutor} ${asTutor === 1 ? 'match' : 'matches'}`) || cards.length > 0, 'My Teaching should show the tutor-side matches')
  log('My Teaching shows only tutor-side matches', `${cards.length} learner card(s), own id absent`)
  await h.click('//button[@aria-label="Me"]')
  await h.click('//div[@aria-label="Switch mode"]//button[contains(., "Learner Mode")]')

  // ---- No user-facing sample data ----
  for (const [route, text] of [['/messaging', 'Messaging is not available yet'], ['/notifications', 'Notifications are not available yet'], ['/network', 'Connections are not available yet'], ['/', 'Suggestions are not available yet']]) {
    await driver.get(`${BASE}${route}`)
    await h.waitText(text)
    assert(!SAMPLE.test(await h.body()), `${route} still shows sample data`)
    log(`${route} honest, no sample data`)
  }
  await driver.get(`${BASE}/find-tutors`)
  await driver.sleep(1500)
  const findTutors = await h.body()
  assert(!SAMPLE.test(findTutors), '/find-tutors still shows sample tutors')
  log('/find-tutors shows no sample tutors', findTutors.includes('Tutor search is not available yet') ? 'unavailable notice' : 'learner profile gate shown first')

  // ---- Legacy routes ----
  await driver.get(`${BASE}/tutor-profile`)
  await h.waitPath('/me')
  log('/tutor-profile redirects to /me')
  await driver.get(`${BASE}/opportunity/opportunity-feed-1`)
  await driver.sleep(1500)
  assert(!SAMPLE.test(await h.body()) && /not found|doesn.t exist|can.t find/i.test(await h.body()), 'sample request id should be Not Found')
  log('sample request id is Not Found')

  // ---- Refresh across two real tabs at the same moment ----
  await h.signIn(DUAL)
  await driver.get(`${BASE}/my-requests`)
  await h.waitPath('/my-requests')
  const original = await driver.executeScript('return localStorage.getItem("refresh_token")')
  const tabA = await driver.getWindowHandle()
  await driver.switchTo().newWindow('tab')
  const tabB = await driver.getWindowHandle()
  await driver.get(`${BASE}/my-requests`)
  await h.waitPath('/my-requests')
  // Same unusable access token in both tabs (shared storage) → both get 401 and refresh together.
  await driver.executeScript(`localStorage.setItem('access_token', '${unusableJwt({ sub: 'x' }, { alg: 'RS256', typ: 'at+jwt' })}')`)
  const at = Date.now() + 1500
  for (const tab of [tabA, tabB]) {
    await driver.switchTo().window(tab)
    await driver.executeScript('setTimeout(() => location.reload(), arguments[0] - Date.now())', at)
  }
  await driver.sleep(9000)
  const outcome = []
  for (const tab of [tabA, tabB]) {
    await driver.switchTo().window(tab)
    outcome.push(await h.path())
  }
  const rotated = await driver.executeScript('return localStorage.getItem("refresh_token")')
  const still = await h.api('/api/v1/users/me')
  assert(outcome.every(p => p === '/my-requests'), `both tabs should stay signed in, got ${outcome.join(', ')}`)
  assert(rotated && rotated !== original, 'the refresh token should have rotated')
  assert(still.status === 200, `session should still work, /users/me → ${still.status}`)
  log('two tabs refreshed at the same moment and both stayed signed in', `tabs ${outcome.join(' + ')}, refresh rotated, /users/me 200`)
  await driver.switchTo().window(tabB); await driver.close(); await driver.switchTo().window(tabA)

  // ---- FIX-11 avatar after refresh and re-login (Chrome) ----
  await h.signIn(AVATAR)
  await driver.get(`${BASE}/me`)
  await avatarLoaded(driver, h)
  await driver.navigate().refresh()
  await avatarLoaded(driver, h)
  await h.signIn(AVATAR)
  await driver.get(`${BASE}/me`)
  await avatarLoaded(driver, h)
  log('avatar shown after load, refresh and sign-in again (Chrome)')
} catch (error) {
  console.error('\nWave 0 smoke: FAIL —', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}

// ---- FIX-11 avatar in Safari (only if Safari WebDriver is enabled) ----
if (!process.exitCode) {
  let safari
  try {
    safari = await new Builder().forBrowser('safari').build()
  } catch (error) {
    console.log(`– Safari not checked: ${String(error.message).split('\n')[0]}`)
  }
  if (safari) {
    try {
      const s = helpers(safari)
      await s.signIn(AVATAR)
      await safari.get(`${BASE}/me`)
      await avatarLoaded(safari, s)
      await safari.navigate().refresh()
      await avatarLoaded(safari, s)
      log('avatar shown after load and refresh (Safari)')
    } catch (error) {
      console.error('Safari avatar check: FAIL —', error.message)
      process.exitCode = 1
    } finally {
      await safari.quit()
    }
  }
}
if (!process.exitCode) console.log(`\nWave 0 smoke: PASS (${results.length} checks)`)
