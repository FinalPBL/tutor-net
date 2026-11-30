// One-off browser smoke: a REJECTED tutor profile offers "Request verification again" and returns to pending.
//   node e2e/selenium/smoke/tutor-verification-smoke.mjs <tutor email>
// Precondition: an administrator rejected the tutor profile (and, optionally, a certificate) (POST /api/v1/admin/tutors/{id}/verification).
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1000', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'verify-smoke-')), 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const card = () => driver.findElement(By.css('section[aria-label="Verification"]'))
try {
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(process.argv[2])
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 15000)
  await driver.get(`${BASE}/me`)
  await driver.wait(async () => (await driver.findElements(By.css('section[aria-label="Verification"]'))).length > 0, 20000)
  await driver.wait(async () => (await (await card()).getText()).includes('Verification rejected'), 15000, 'rejected status')
  console.log('✓ rejected status shown')
  const button = await (await card()).findElement(By.xpath(".//button[normalize-space()='Request verification again']"))
  await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', button)
  await button.click()
  await driver.wait(async () => { const text = await (await card()).getText(); return text.includes('Verification requested.') && text.includes('Verification pending') }, 15000, 'pending again')
  console.log('✓ verification requested; status back to pending')
  // Optional: a certificate rejected by an administrator can be sent for review again.
  const certificates = await driver.findElement(By.css('section[aria-label="Certificates"]'))
  const again = await certificates.findElements(By.xpath(".//button[normalize-space()='Request review again']"))
  if (again.length) {
    await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', again[0])
    await again[0].click()
    await driver.wait(async () => (await certificates.getText()).includes('was sent for review again'), 15000, 'certificate resubmitted')
    console.log('✓ rejected certificate sent for review again')
  }
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await driver.quit()
}
