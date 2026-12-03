// One-off browser smoke for Notifications (not part of the regression suite).
//   node e2e/selenium/smoke/notification-smoke.mjs <email>
// Needs Identity, Marketplace and Notification :8087 behind the local edge, and Vite :5173.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const EMAIL = process.argv[2]
const PASSWORD = E2E_PASSWORD
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1000', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'notif-smoke-')), 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const badge = async () => {
  const labels = await driver.findElements(By.xpath("//*[contains(normalize-space(), 'unread notifications') and contains(@class, 'sr-only')]"))
  return labels.length ? Number((await labels[0].getAttribute('textContent')).trim().split(' ')[0]) : 0
}
try {
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(EMAIL)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 15000)
  await driver.get(`${BASE}/notifications`)
  await driver.wait(async () => (await driver.findElements(By.css('[data-notification-id]'))).length > 0, 15000, 'notifications listed')
  const rows = await driver.findElements(By.css('[data-notification-id]'))
  const before = await badge()
  log('notifications listed from the server', `${rows.length} rows, badge ${before}`)
  const unreadButtons = await driver.findElements(By.xpath("//button[normalize-space()='Mark as read']"))
  if (unreadButtons.length) {
    await unreadButtons[0].click()
    await driver.wait(async () => (await driver.findElements(By.xpath("//button[normalize-space()='Mark as read']"))).length === unreadButtons.length - 1, 10000, 'row marked read')
    await driver.wait(async () => (await badge()) === before - 1, 10000, `badge ${before - 1}`)
    log('marked one read; badge decreased', `${before} → ${before - 1}`)
  }
  if ((await driver.findElements(By.xpath("//button[normalize-space()='Mark as unread']"))).length) throw new Error('mark as unread offered')
  await driver.findElement(By.xpath("//button[normalize-space()='View request']")).click()
  await driver.wait(async () => /\/opportunity\/[0-9a-f-]{36}$/.test(new URL(await driver.getCurrentUrl()).pathname), 10000, 'detail route')
  await driver.wait(async () => (await driver.findElement(By.css('body')).getText()).includes('Sessions per week'), 15000, 'real request detail')
  log('View request opens the real request detail')
  await driver.get(`${BASE}/notifications`)
  await driver.wait(async () => (await driver.findElements(By.css('[data-notification-id]'))).length > 0, 15000, 'notifications listed again')
  // Shown only while something is unread (opening a request marks its notification read).
  const [markAll] = await driver.findElements(By.xpath("//button[normalize-space()='Mark all as read']"))
  if (!markAll && (await badge()) !== 0) throw new Error('unread left but no Mark all as read')
  if (markAll && await markAll.isEnabled()) {
    await markAll.click()
    await driver.wait(async () => (await badge()) === 0 && (await driver.findElements(By.xpath("//button[normalize-space()='Mark as read']"))).length === 0, 10000, 'all read')
    log('mark all as read; badge cleared')
  }
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
