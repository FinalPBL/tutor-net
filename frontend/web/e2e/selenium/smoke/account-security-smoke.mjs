// One-off browser smoke for Account & Security on My Profile (not part of the regression suite).
//   node e2e/selenium/smoke/account-security-smoke.mjs
// Creates a throwaway verified account (Identity + Mailpit), so shared test accounts keep their password.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { api, createVerifiedAccount, loginApi } from '../helpers/backend.js'
import { E2E_PASSWORD, emailFor } from '../config.js'

const BASE = 'http://localhost:5173'
const NEW_PASSWORD = 'TutorNET changed passphrase 2026!!'
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const email = emailFor(`security-${Date.now()}`)
await createVerifiedAccount(email)
log('throwaway account created and verified', email)

const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1000', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'security-smoke-')), 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 15000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const button = label => driver.findElement(By.xpath(`//button[normalize-space()='${label}']`))
const type = async (id, value) => { const el = await driver.findElement(By.id(id)); await el.clear(); await el.sendKeys(value) }
try {
  await driver.get(`${BASE}/login`)
  await type('identifier', email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 15000)

  const other = await loginApi(email) // a second session of the same account
  if (other.status !== 200) throw new Error(`second login ${other.status}`)
  await driver.get(`${BASE}/me`)
  await (await button('Account settings')).click()
  await driver.wait(async () => (await driver.findElements(By.css('[data-session-id]'))).length === 2, 15000, 'two sessions listed')
  await waitText('This device')
  log('sessions listed', '2 (this device + other)')
  await driver.findElement(By.xpath("//li[@data-session-id][.//p[normalize-space()='Other session']]//button[normalize-space()='Sign out']")).click()
  await driver.wait(async () => (await driver.findElements(By.css('[data-session-id]'))).length === 1, 15000, 'other session signed out')
  const refresh = await api('/api/v1/auth/token/refresh', { refreshToken: other.data.refreshToken })
  if (refresh.status === 200) throw new Error('revoked session could still refresh')
  log('other session signed out; its refresh token is refused', String(refresh.status))
  await (await button('Close')).click()

  await (await button('Change Password')).click()
  await type('current-password', 'wrong passphrase for this account!!')
  await type('new-password', NEW_PASSWORD)
  await type('confirm-new-password', NEW_PASSWORD)
  await (await button('Change password')).click()
  await waitText('Your current password is incorrect.')
  log('wrong current password rejected by Identity')
  await type('current-password', E2E_PASSWORD)
  await (await button('Change password')).click()
  await waitText('Your password was changed.')
  log('password changed')
  await (await button('Sign in again')).click()
  await driver.wait(async () => (await driver.getCurrentUrl()).includes('/login'), 10000, 'back to login')
  const oldLogin = await loginApi(email)
  const newLogin = await loginApi(email, NEW_PASSWORD)
  if (oldLogin.status !== 401 || newLogin.status !== 200) throw new Error(`old ${oldLogin.status}, new ${newLogin.status}`)
  log('old password refused (401), new password works (200)')
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
