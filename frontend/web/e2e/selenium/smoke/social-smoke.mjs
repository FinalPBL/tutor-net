// One-off browser smoke for Social Content on Home (not part of the regression suite).
//   node e2e/selenium/smoke/social-smoke.mjs <email>
// Needs the local stack (Identity, Social Content :8086 behind the local edge, Vite :5173).
import { Builder, By, until } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { writeFileSync, mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Buffer } from 'node:buffer'

const BASE = 'http://localhost:5173'
const EMAIL = process.argv[2]
const PASSWORD = E2E_PASSWORD
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)

const dir = mkdtempSync(join(tmpdir(), 'social-smoke-'))
const imagePath = join(dir, 'pixel.png')
writeFileSync(imagePath, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64'))

const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1000', `--user-data-dir=${join(dir, 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const text = () => driver.findElement(By.css('body')).getText()
const waitText = async (value, timeout = 15000) => driver.wait(async () => (await text()).includes(value), timeout, `text "${value}"`)
try {
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.css('input[name="identifier"], #identifier, input[type="email"]')).sendKeys(EMAIL)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 15000)
  await driver.get(`${BASE}/`)
  await driver.wait(until.elementLocated(By.css('[role="tabpanel"]')), 15000)
  log('signed in and Home loaded')

  const marker = `Smoke post ${Date.now()}`
  await driver.findElement(By.xpath("//button[contains(., 'Share what you')]")).click()
  await driver.findElement(By.css('#post-content')).sendKeys(marker)
  await driver.findElement(By.css('input[aria-label="Choose a photo"]')).sendKeys(imagePath)
  await driver.findElement(By.xpath("//button[normalize-space()='Post']")).click()
  await waitText('Post published.', 20000)
  log('published with an image through the presigned upload')

  const card = async () => driver.findElement(By.xpath(`//*[@data-social-post-id][.//*[contains(., '${marker}')]]`))
  await driver.wait(async () => (await driver.findElements(By.xpath(`//*[@data-social-post-id][.//*[contains(., '${marker}')]]`))).length > 0, 15000, 'post in feed')
  await driver.wait(async () => (await (await card()).findElements(By.css('img[alt="Post image"]'))).length > 0, 15000, 'image shown')
  const src = await (await card()).findElement(By.css('img[alt="Post image"]')).getAttribute('src')
  log('post and image shown in the feed', new URL(src).host)
  if (!(await (await card()).getText()).includes('You')) throw new Error('own post not labelled "You"')

  await (await card()).findElement(By.css('button[aria-label="Like"]')).click()
  await driver.wait(async () => (await (await card()).findElement(By.css('button[aria-label="Like"]')).getAttribute('aria-pressed')) === 'true', 10000, 'liked')
  await driver.wait(async () => (await (await card()).getText()).includes('1 like'), 10000, 'like count')
  log('liked (server count 1)')

  await (await card()).findElement(By.css('button[aria-label="Comment"]')).click()
  const box = await (await card()).findElement(By.css('textarea[id^="comment-"]'))
  await box.sendKeys('Smoke comment')
  await (await card()).findElement(By.xpath(".//button[normalize-space()='Comment' and @type='submit']")).click()
  await driver.wait(async () => (await (await card()).findElements(By.css('[data-comment-id]'))).length === 1, 10000, 'comment listed')
  log('commented')

  await driver.navigate().refresh()
  await driver.wait(async () => (await driver.findElements(By.xpath(`//*[@data-social-post-id][.//*[contains(., '${marker}')]]`))).length > 0, 15000, 'post after reload')
  const after = await (await card()).getText()
  if (!after.includes('1 like') || !after.includes('1 comment')) throw new Error(`counts after reload: ${after}`)
  log('like and comment counts persist after reload')

  await (await card()).findElement(By.xpath(".//button[normalize-space()='Delete post']")).click()
  await driver.findElement(By.xpath("//dialog[@open]//button[normalize-space()='Delete post']")).click()
  await driver.wait(async () => (await driver.findElements(By.xpath(`//*[@data-social-post-id][.//*[contains(., '${marker}')]]`))).length === 0, 15000, 'post removed')
  log('deleted own post')
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  await driver.takeScreenshot().then(png => writeFileSync(join(dir, 'failure.png'), png, 'base64'))
  console.log('screenshot:', join(dir, 'failure.png'))
  process.exitCode = 1
} finally {
  await driver.quit()
}
