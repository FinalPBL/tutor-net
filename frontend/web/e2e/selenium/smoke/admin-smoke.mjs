// One-off browser smoke for the Admin Dashboard (not part of the regression suite).
//   node e2e/selenium/smoke/admin-smoke.mjs <admin email> <tutor email>
// Needs Identity + Mailpit, Profile, Skill and Social Content behind the local edge, and Vite :5173.
// Creates and verifies a throwaway account (granted TUTOR, locked and unlocked), creates and
// deactivates a fixture subject, and hides then restores one post. Decides one pending tutor
// profile if any is listed.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Buffer } from 'node:buffer'

const BASE = 'http://localhost:5173'
const EDGE = 'http://localhost:8090'
const MAILPIT = 'http://localhost:58025'
const [ADMIN, TUTOR] = process.argv.slice(2)
const PASSWORD = E2E_PASSWORD
const stamp = Date.now().toString(36)
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1366,1100', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'admin-smoke-')), 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 15000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const click = async xpath => { const element = await driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], 15000, xpath); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', element); await element.click() }
async function confirmWithReason(label, reason = 'Admin smoke test') {
  const box = await driver.wait(async () => (await driver.findElements(By.css('dialog[open] #admin-action-reason')))[0], 10000, 'reason box')
  await box.sendKeys(reason)
  await click(`//dialog[@open]//button[normalize-space()='${label}']`)
}
async function signIn(email) {
  await driver.manage().deleteAllCookies()
  await driver.get(`${BASE}/login`)
  await driver.executeScript('localStorage.clear()')
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 20000, `signed in as ${email}`)
}
async function verifiedAccount() {
  const email = `admin-smoke-${stamp}@example.test`
  const created = await fetch(`${EDGE}/api/v1/auth/register`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email, password: PASSWORD }) })
  if (!created.ok) throw new Error(`register ${created.status}`)
  for (let i = 0; i < 20; i += 1) {
    const list = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${email}`)}`)).json()
    const id = list.messages?.[0]?.ID
    const token = id && (await (await fetch(`${MAILPIT}/api/v1/message/${id}`)).json()).Text.match(/token=([A-Za-z0-9_-]{43})/)?.[1]
    if (token) {
      const confirmed = await fetch(`${EDGE}/api/v1/auth/verification/confirm`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token }) })
      if (!confirmed.ok) throw new Error(`verify ${confirmed.status}`)
      return email
    }
    await new Promise(resolve => setTimeout(resolve, 1000))
  }
  throw new Error('no verification mail')
}
try {
  // Guest and non-admin are refused.
  await driver.get(`${BASE}/admin/users`)
  await driver.wait(async () => (await driver.getCurrentUrl()).includes('/login'), 10000, 'guest redirected to login')
  log('guest is sent to sign-in')
  await signIn(TUTOR)
  await driver.get(`${BASE}/admin/users`)
  await waitText('Admin access required')
  log('tutor account is refused the dashboard')

  const target = await verifiedAccount()
  await signIn(ADMIN)
  await driver.get(`${BASE}/me`)
  await click("//a[normalize-space()='Open admin dashboard']")
  await driver.wait(async () => (await driver.getCurrentUrl()).endsWith('/admin/users'), 10000)
  await driver.wait(async () => (await driver.findElements(By.css('table[aria-label="Users"] tbody tr'))).length > 0, 15000, 'users table')
  log('admin opens the dashboard from My Profile; users listed', (await body()).match(/Page \d+ of \d+ · \d+ total/)?.[0])

  // Find the throwaway account, grant TUTOR, lock and unlock.
  await driver.findElement(By.id('admin-user-email')).sendKeys(target)
  await click("//button[normalize-space()='Search']")
  await click(`//a[normalize-space()='${target}']`)
  await waitText('Email verified')
  await click("//button[@aria-label='Grant role TUTOR']")
  await confirmWithReason('Grant role')
  await waitText('Role TUTOR granted.')
  await driver.wait(async () => (await driver.findElements(By.xpath("//button[@aria-label='Remove role TUTOR']"))).length > 0, 10000)
  log('TUTOR role granted with a reason', target)
  await click("//button[normalize-space()='Lock account']")
  await confirmWithReason('Lock account')
  await waitText('LOCKED')
  const locked = await fetch(`${EDGE}/api/v1/auth/login`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: target, password: PASSWORD }) })
  if (locked.ok) throw new Error('locked account could sign in')
  await click("//button[normalize-space()='Unlock account']")
  await confirmWithReason('Unlock account')
  await waitText('Unlock account — done.')
  const unlocked = await fetch(`${EDGE}/api/v1/auth/login`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: target, password: PASSWORD }) })
  const roles = unlocked.ok ? JSON.parse(Buffer.from((await unlocked.json()).accessToken.split('.')[1], 'base64url').toString()).roles : null
  if (!roles?.includes('TUTOR')) throw new Error(`after unlock: ${unlocked.status} ${roles}`)
  log('lock refuses sign-in, unlock restores it; new token carries TUTOR', `${locked.status} → ${unlocked.status}`)

  // Roles & permissions page loads the real permission list.
  await click("//a[normalize-space()='Roles & permissions']")
  await driver.wait(async () => (await driver.findElements(By.css('[data-permission]'))).length > 0, 15000, 'permissions')
  log('roles & permissions listed', `${(await driver.findElements(By.css('[data-permission]'))).length} permissions`)

  // Tutor verification: decide the first pending profile, if any.
  await click("//a[normalize-space()='Tutor verification']")
  await driver.wait(async () => /No tutor profiles|Review/.test(await body()), 15000)
  const review = await driver.findElements(By.xpath("//table[@aria-label='Tutor profiles']//a[normalize-space()='Review']"))
  if (review.length) {
    await review[0].click()
    await click("//button[normalize-space()='Approve']")
    await click("//dialog[@open]//button[normalize-space()='Approve']")
    await waitText('approved.')
    log('pending tutor profile approved')
  } else log('no pending tutor profile to decide')

  await click("//a[normalize-space()='Certificates']")
  await driver.wait(async () => /No certificates|Certificate/.test(await body()), 15000)
  log('certificates listed by status')

  // Catalog: add a subject, then deactivate it.
  await click("//a[normalize-space()='Subjects']")
  await click("//button[normalize-space()='Add subject']")
  const code = `SMOKE_${stamp.toUpperCase()}`
  await driver.findElement(By.id('catalog-code')).sendKeys(code)
  await driver.findElement(By.id('catalog-name')).sendKeys(`Smoke subject ${stamp}`)
  await click("//dialog[@open]//button[normalize-space()='Add subject']")
  await waitText('Subject created.')
  await waitText(code)
  await click(`//button[@aria-label='Deactivate Smoke subject ${stamp}']`)
  await click("//dialog[@open]//button[normalize-space()='Deactivate']")
  await waitText(`Smoke subject ${stamp} deactivated.`)
  log('subject created and deactivated', code)

  // Moderation: hide and restore the newest post.
  await click("//a[normalize-space()='Moderation']")
  const first = await driver.wait(async () => (await driver.findElements(By.css('[data-moderation-post]')))[0], 15000, 'posts')
  const postId = await first.getAttribute('data-moderation-post')
  const card = () => driver.findElement(By.css(`[data-moderation-post="${postId}"]`))
  await (await card()).findElement(By.xpath(".//button[normalize-space()='Hide']")).click()
  await click("//dialog[@open]//button[normalize-space()='Hide']")
  await driver.wait(async () => (await (await card()).getText()).includes('HIDDEN'), 10000, 'hidden')
  await (await card()).findElement(By.xpath(".//button[normalize-space()='Restore']")).click()
  await click("//dialog[@open]//button[normalize-space()='Restore']")
  await driver.wait(async () => (await (await card()).getText()).includes('ACTIVE'), 10000, 'restored')
  log('post hidden and restored', postId.slice(0, 8))
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
