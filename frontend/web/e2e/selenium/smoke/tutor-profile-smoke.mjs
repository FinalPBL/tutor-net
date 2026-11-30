// One-off browser smoke for the tutor My Profile and public tutor profile (not part of the regression suite).
//   node e2e/selenium/smoke/tutor-profile-smoke.mjs <tutor email>
// Needs Identity, Profile, Skill and Marketplace behind the local edge, and Vite :5173. The account
// must carry the TUTOR role.
import { Builder, By, Key } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const EMAIL = process.argv[2]
const PASSWORD = E2E_PASSWORD
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const dir = mkdtempSync(join(tmpdir(), 'tutor-smoke-'))
const pdf = join(dir, 'certificate.pdf')
writeFileSync(pdf, '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj 2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj 3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 10 10]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n')
const options = new chrome.Options().addArguments('--headless=new', '--window-size=1280,1100', `--user-data-dir=${join(dir, 'profile')}`)
const driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build()
const section = label => driver.findElement(By.css(`section[aria-label="${label}"]`))
const sectionText = async label => (await section(label)).getText()
const waitIn = (label, value, timeout = 15000) => driver.wait(async () => (await sectionText(label)).includes(value), timeout, `${label}: "${value}"`)
const click = async (root, xpath) => (await root.findElement(By.xpath(xpath))).click()
const type = async (css, value) => { const input = await driver.findElement(By.css(css)); await input.sendKeys(Key.chord(Key.COMMAND, 'a'), Key.BACK_SPACE); await input.sendKeys(value) }
const stamp = Date.now().toString().slice(-6)
try {
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(EMAIL)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => !(await driver.getCurrentUrl()).includes('/login'), 15000)
  await driver.get(`${BASE}/me`)
  await driver.wait(async () => (await driver.findElements(By.css('section[aria-label="Teaching information"]'))).length > 0, 20000, 'tutor profile page')
  log('My Profile opened in tutor mode')

  // Personal information (full name makes the tutor profile public).
  await driver.findElement(By.xpath("//button[normalize-space()='Edit Profile']")).click()
  await type('#profile-name', `Smoke Tutor ${stamp}`)
  await driver.findElement(By.xpath("//button[normalize-space()='Save Profile']")).click()
  await driver.wait(async () => (await driver.findElement(By.css('body')).getText()).includes(`Smoke Tutor ${stamp}`), 15000, 'name saved')
  log('full name saved', `Smoke Tutor ${stamp}`)

  // Teaching information: years + Hybrid + an area.
  if ((await (await section('Teaching information')).findElements(By.xpath(".//button[normalize-space()='Edit']"))).length) await click(await section('Teaching information'), ".//button[normalize-space()='Edit']")
  await type('#tutor-experience-years', '4')
  await click(await section('Teaching information'), ".//button[normalize-space()='Hybrid']")
  const areas = await (await section('Teaching information')).findElements(By.css('button[aria-pressed][value]'))
  if (areas.length && (await areas[0].getAttribute('aria-pressed')) !== 'true') await areas[0].click()
  await click(await section('Teaching information'), ".//button[@type='submit']")
  await waitIn('Teaching information', '4 years')
  await waitIn('Teaching information', 'Hybrid')
  log('teaching information saved', (await sectionText('Teaching information')).replace(/\s+/g, ' ').slice(0, 120))

  // Skill teaching pairs.
  await click(await section('Teaching capabilities'), ".//button[normalize-space()='Edit']")
  await driver.wait(async () => (await driver.findElements(By.css('#capability-subjects button[aria-pressed]'))).length > 1, 15000, 'subject catalog')
  const pick = async (fieldset, index) => { const items = await driver.findElements(By.css(`${fieldset} button[aria-pressed]`)); if ((await items[index].getAttribute('aria-pressed')) !== 'true') await items[index].click(); return items[index].getText() }
  const subject = await pick('#capability-subjects', 1)
  const grade = await pick('#capability-grades', 1)
  const skillChips = await driver.findElements(By.css('#capability-skills button[aria-pressed]'))
  const skill = skillChips.length ? await pick('#capability-skills', 0) : null
  await click(await section('Teaching capabilities'), ".//button[@type='submit']")
  await waitIn('Teaching capabilities', 'Teaching capabilities saved.')
  await waitIn('Teaching capabilities', subject)
  if (skill) await waitIn('Teaching capabilities', skill)
  log('subjects, grades and skills saved via Skill', `${subject} / ${grade}${skill ? ` / ${skill}` : ''}`)

  // Rate per session.
  await click(await section('Rates'), ".//button[@aria-label='Add rate: Per session' or @aria-label='Edit rate: Per session']")
  await type('#rate-SESSION', '150000')
  await click(await section('Rates'), ".//button[@type='submit']")
  await waitIn('Rates', '150,000 VND / session')
  log('session rate saved')

  // Experience: add then delete.
  const title = `Smoke experience ${stamp}`
  await click(await section('Experience'), ".//button[normalize-space()='Add experience']")
  await type('#experience-title', title)
  await type('#experience-organization', 'Smoke Center')
  await click(await section('Experience'), ".//button[@type='submit']")
  await waitIn('Experience', title)
  log('experience added')
  await click(await section('Experience'), `.//button[@aria-label='Delete experience: ${title}']`)
  await driver.findElement(By.xpath("//dialog[@open]//button[normalize-space()='Delete']")).click()
  await driver.wait(async () => !(await sectionText('Experience')).includes(title), 15000, 'experience removed')
  log('experience deleted')

  // Certificate: upload, open, delete.
  const certificate = `Smoke certificate ${stamp}`
  await click(await section('Certificates'), ".//button[normalize-space()='Add certificate']")
  await type('#certificate-name', certificate)
  await driver.findElement(By.css('#certificate-file')).sendKeys(pdf)
  await click(await section('Certificates'), ".//button[@type='submit']")
  await waitIn('Certificates', 'Certificate uploaded.', 20000)
  await waitIn('Certificates', 'Pending review')
  log('certificate uploaded (multipart) and pending review')
  await click(await section('Certificates'), `.//button[@aria-label='View file: ${certificate}']`)
  await driver.wait(async () => (await (await section('Certificates')).findElements(By.xpath(".//a[normalize-space()='Open file']"))).length > 0, 15000, 'signed link')
  const href = await (await section('Certificates')).findElement(By.xpath(".//a[normalize-space()='Open file']")).getAttribute('href')
  const file = await fetch(href)
  if (!file.ok || !(await file.text()).startsWith('%PDF')) throw new Error(`certificate link answered ${file.status}`)
  log('certificate file opened through the signed link', new URL(href).host)
  await click(await section('Certificates'), `.//button[@aria-label='Delete certificate: ${certificate}']`)
  await driver.findElement(By.xpath("//dialog[@open]//button[normalize-space()='Delete']")).click()
  await driver.wait(async () => !(await sectionText('Certificates')).includes(certificate), 15000, 'certificate removed')
  log('certificate deleted')

  await waitIn('Verification', 'Verification pending')
  await waitIn('Verification', 'Visible to learners')
  if ((await (await section('Verification')).findElements(By.xpath(".//button[normalize-space()='Request verification again']"))).length) throw new Error('resubmit offered while PENDING')
  log('verification pending, profile public, no resubmit offered')

  const publicLink = await driver.findElement(By.xpath("//a[normalize-space()='View public profile']"))
  await driver.executeScript('arguments[0].scrollIntoView({ block: "center" })', publicLink)
  await publicLink.click()
  await driver.wait(async () => (await driver.findElement(By.css('main')).getText()).includes(`Smoke Tutor ${stamp}`), 15000, 'public profile')
  const pub = await driver.findElement(By.css('main')).getText()
  for (const expected of ['Hybrid', '150,000 VND / session', subject]) if (!pub.includes(expected)) throw new Error(`public profile lacks ${expected}`)
  log('public tutor profile shows the saved data')
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  await driver.takeScreenshot().then(png => writeFileSync(join(dir, 'failure.png'), png, 'base64'))
  console.log('screenshot:', join(dir, 'failure.png'))
  process.exitCode = 1
} finally {
  await driver.quit()
}
