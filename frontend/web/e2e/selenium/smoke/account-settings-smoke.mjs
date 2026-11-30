// One-off browser smoke for Account settings (not part of the regression suite). DESTRUCTIVE for the
// account it runs on: changes its username and email, then disables it. Use a throwaway, verified account.
//   node e2e/selenium/smoke/account-settings-smoke.mjs <email>
// Needs Identity + Mailpit (API :58025) behind the local edge, and Vite :5173.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const MAILPIT = 'http://localhost:58025'
const EMAIL = process.argv[2]
const PASSWORD = E2E_PASSWORD
const stamp = Date.now().toString(36)
const USERNAME = `smoke_${stamp}`
const NEW_EMAIL = `changed-${stamp}@example.test`
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1100', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'account-smoke-')), 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 15000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const block = title => driver.findElement(By.css(`section[aria-label="${title}"]`))
const button = async (root, label) => { const element = await root.findElement(By.xpath(`.//button[normalize-space()='${label}']`)); await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', element); return element }
async function signIn(identifier) {
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(identifier)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 20000, `signed in as ${identifier}`)
}
async function openSettings() {
  await driver.get(`${BASE}/me`)
  const open = await driver.wait(async () => (await driver.findElements(By.xpath("//button[normalize-space()='Account settings']")))[0], 20000)
  await open.click()
  await driver.wait(async () => (await driver.findElements(By.css('section[aria-label="Sign-in methods"] li'))).length > 0, 15000, 'sign-in methods')
}
async function mailLink(to) {
  for (let i = 0; i < 20; i += 1) {
    const list = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${to}`)}`)).json()
    const id = list.messages?.[0]?.ID
    if (id) {
      const text = (await (await fetch(`${MAILPIT}/api/v1/message/${id}`)).json()).Text
      const token = text.match(/token=([A-Za-z0-9_-]{43})/)?.[1]
      if (token) return token
    }
    await new Promise(resolve => setTimeout(resolve, 1000))
  }
  throw new Error(`no mail for ${to}`)
}
try {
  await signIn(EMAIL)
  await openSettings()
  log('sign-in methods listed', await (await block('Sign-in methods')).getText())

  // Username: availability + change (ends every session) + sign in with it.
  await driver.findElement(By.id('account-username')).sendKeys(USERNAME)
  await (await button(await block('Username'), 'Check availability')).click()
  await waitText(`${USERNAME} is available.`)
  await driver.findElement(By.id('account-username-password')).sendKeys(PASSWORD)
  await (await button(await block('Username'), 'Change username')).click()
  await waitText(`Your username is now ${USERNAME}`)
  await (await button(await block('Username'), 'Sign in again')).click()
  await driver.wait(async () => (await driver.getCurrentUrl()).includes('/login'), 10000)
  await signIn(USERNAME)
  log('username changed and used to sign in', USERNAME)

  // Email change: request → link from Mailpit opened while signed in → confirmed.
  await openSettings()
  await driver.findElement(By.id('account-new-email')).sendKeys(NEW_EMAIL)
  await driver.findElement(By.id('account-email-password')).sendKeys(PASSWORD)
  await (await button(await block('Email address'), 'Send confirmation link')).click()
  await waitText('We sent a confirmation link to')
  const token = await mailLink(NEW_EMAIL)
  await driver.get(`${BASE}/verify-email#token=${token}`)
  await waitText('Email address changed', 20000)
  log('email change confirmed through the emailed link', NEW_EMAIL)
  await signIn(NEW_EMAIL)
  log('signed in with the new email')

  // Disable account → the account can no longer sign in.
  await openSettings()
  await driver.findElement(By.id('account-disable-password')).sendKeys(PASSWORD)
  await (await button(await block('Disable account'), 'Disable my account')).click()
  await driver.findElement(By.xpath("//dialog[@open]//button[normalize-space()='Disable account']")).click()
  await driver.wait(async () => (await driver.getCurrentUrl()).includes('/login'), 15000, 'signed out after disabling')
  const login = await fetch('http://localhost:8090/api/v1/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: NEW_EMAIL, password: PASSWORD }) })
  if (login.ok) throw new Error('disabled account could still sign in')
  log('account disabled; sign-in now refused', String(login.status))
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
