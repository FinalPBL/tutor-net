// One-off browser smoke for FIX-12 — Authentication & Role UX (not part of the regression suite).
//   node e2e/selenium/smoke/auth-role-ux-smoke.mjs <verified LEARNER+TUTOR test email> [TUTOR-only test email]
// Creates one new verified learner, then checks against the real local stack: Learner mode by
// default, the mode remembered per account after a reload, Tutor mode only with TUTOR, the honest
// Become a Tutor page, and the session-ended notice. Uses the suite password; changes no roles.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { E2E_PASSWORD, emailFor } from '../config.js'
import { createVerifiedAccount } from '../helpers/backend.js'

const BASE = 'http://localhost:5173'
const [TUTOR, TUTOR_ONLY] = process.argv.slice(2)
if (!TUTOR) throw new Error('usage: auth-role-ux-smoke.mjs <LEARNER+TUTOR email>')
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const dir = mkdtempSync(join(tmpdir(), 'auth-role-ux-smoke-'))
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1366,900', `--user-data-dir=${join(dir, 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const path = async () => new URL(await driver.getCurrentUrl()).pathname
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 20000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const waitPath = (value, timeout = 20000) => driver.wait(async () => (await path()) === value, timeout, `path ${value}`)
const find = async (xpath, timeout = 15000) => driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], timeout, xpath)
const click = async xpath => { const element = await find(xpath); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', element); await element.click() }
const assert = (value, message) => { if (!value) throw new Error(message) }
const openMenu = () => click('//button[@aria-label="Me"]')

async function signIn(email) {
  await driver.get(`${BASE}/login`)
  await driver.executeScript('localStorage.removeItem("access_token"); localStorage.removeItem("refresh_token"); sessionStorage.clear()')
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => (await path()) !== '/login', 30000, `signed in as ${email}`)
}

try {
  // 1. A new account: Learner only, honest Become a Tutor.
  const learner = emailFor('fix12-learner')
  await createVerifiedAccount(learner)
  await signIn(learner)
  log('new learner signed in', await path())
  await openMenu()
  await find('//button[@role="menuitem"][contains(., "Become a Tutor")][contains(., "Not available yet")]')
  assert(!(await body()).includes('Switch Mode'), 'a learner must not see Switch Mode')
  log('menu: Become a Tutor — Not available yet, no Switch Mode')
  await click('//button[@role="menuitem"][contains(., "Become a Tutor")]')
  await waitPath('/become-a-tutor')
  await waitText('Tutor registration is not available yet')
  const apply = await find('//button[starts-with(normalize-space(.), "Apply to Become a Tutor")]')
  assert(!(await apply.isEnabled()), 'apply must be disabled')
  assert(!/Application submitted|Under review|Demo Mode/.test(await body()), 'no simulated status')
  log('Become a Tutor is honest and offers no submit')
  await driver.get(`${BASE}/find-requests`)
  await waitPath('/my-requests')
  log('learner cannot open the Tutor workspace', '/find-requests → /my-requests')

  // 2. LEARNER+TUTOR: Learner mode first, Tutor mode remembered after reload.
  await driver.executeScript('localStorage.removeItem("tutornet.account-mode.v1")')
  await signIn(TUTOR)
  await driver.get(`${BASE}/find-requests`)
  await waitPath('/my-requests')
  log('LEARNER+TUTOR opens in Learner mode by default')
  await openMenu()
  await click('//div[@aria-label="Switch mode"]//button[contains(., "Tutor Mode")]')
  await driver.get(`${BASE}/find-requests`)
  await driver.navigate().refresh()
  await driver.sleep(1500)
  assert((await path()) === '/find-requests', `Tutor mode should survive a reload, got ${await path()}`)
  const saved = await driver.executeScript('return localStorage.getItem("tutornet.account-mode.v1")')
  assert(/"tutor"/.test(saved) && !/eyJ/.test(saved), 'preference stores only account id → mode')
  log('Tutor mode remembered after reload', saved)

  // 3. Session ended: an unusable access + refresh token → refresh fails → notice on /login.
  await driver.executeScript(`localStorage.setItem('access_token', 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ4In0.invalid'); localStorage.setItem('refresh_token', '${'x'.repeat(43)}')`)
  await driver.get(`${BASE}/my-requests`)
  await waitPath('/login', 30000)
  assert(new URL(await driver.getCurrentUrl()).search === '?session=ended', 'login opened with the session-ended reason')
  await waitText('Your session has ended')
  log('ended session shows the notice before sign-in')

  // 4. The account switches back cleanly for later runs.
  await signIn(TUTOR)
  await openMenu()
  await click('//div[@aria-label="Switch mode"]//button[contains(., "Learner Mode")]')
  log('tutor account switched back to Learner mode')

  // 5. Optional: a TUTOR-only account always uses Tutor mode and has no Switch Mode.
  if (TUTOR_ONLY) {
    await signIn(TUTOR_ONLY)
    await driver.get(`${BASE}/my-requests`)
    await waitPath('/find-requests')
    await openMenu()
    await driver.sleep(500)
    assert(!(await body()).includes('Switch Mode'), 'a TUTOR-only account has no Switch Mode')
    log('TUTOR-only account uses Tutor mode without switching', '/my-requests → /find-requests')
  }
  console.log('\nFIX-12 smoke: PASS')
} catch (error) {
  console.error('\nFIX-12 smoke: FAIL —', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
