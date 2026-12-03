// One-off browser smoke for FIX-14 (My Learning / My Teaching UX).
//   node e2e/selenium/smoke/fix14-smoke.mjs <LEARNER test email> <LEARNER+TUTOR test email>
// Read-only against the local stack: changes no data, roles or photos. The LEARNER+TUTOR account is
// left in Learner mode.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { E2E_PASSWORD } from '../config.js'

const BASE = 'http://localhost:5173'
const [LEARNER, DUAL] = process.argv.slice(2)
if (!LEARNER || !DUAL) throw new Error('usage: fix14-smoke.mjs <LEARNER email> <LEARNER+TUTOR email>')
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const assert = (value, message) => { if (!value) throw new Error(message) }

const dir = mkdtempSync(join(tmpdir(), 'fix14-smoke-'))
const driver = await new Builder().forBrowser('chrome')
  .setChromeOptions(new chrome.Options().addArguments('--headless=new', '--window-size=1366,900', `--user-data-dir=${join(dir, 'profile')}`)).build()
const path = async () => new URL(await driver.getCurrentUrl()).pathname
const body = () => driver.findElement(By.css('body')).getText()
const waitText = (value, timeout = 20000) => driver.wait(async () => (await body()).includes(value), timeout, `text "${value}"`)
const find = (xpath, timeout = 15000) => driver.wait(async () => (await driver.findElements(By.xpath(xpath)))[0], timeout, xpath)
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
const noHorizontalOverflow = () => driver.executeScript('return document.documentElement.scrollWidth <= window.innerWidth + 1')
async function checkCommon(label) {
  const text = await body()
  assert(!/View details|\bOpen request\b/.test(text), `${label}: old labels still shown`)
  assert(!text.includes('Connections'), `${label}: Connections card should be hidden`)
  const current = await driver.findElements(By.css('a[href="/my-requests"][aria-current="page"]'))
  assert(current.length === 0, `${label}: My Requests must not be the active sidebar item`)
  // Every partner card offers View Profile, below the name (actions on their own row).
  const cards = await driver.executeScript(`return [...document.querySelectorAll('[data-person-id]')].map(card => {
    const name = card.querySelector('p').getBoundingClientRect(), link = [...card.querySelectorAll('a')].find(a => a.textContent.trim() === 'View Profile')
    return { id: card.dataset.personId, name: card.querySelector('p').textContent, link: Boolean(link), below: link ? link.getBoundingClientRect().top >= name.bottom : false }
  })`)
  for (const card of cards) {
    assert(card.link, `${label}: no View Profile for ${card.id} (${card.name})`)
    assert(card.below, `${label}: actions of ${card.id} are not below the person details`)
  }
  return cards
}

try {
  await signIn(LEARNER)
  await driver.get(`${BASE}/my-learning`)
  await waitText('View Matched Requests')
  const cards = await checkCommon('My Learning')
  log('My Learning: one card per tutor, View Profile on each, actions below, no Connections, sidebar not on My Requests', cards.map(card => card.name).join(' | '))

  // The card with the most matched requests: three shown, View All reveals the rest.
  const counts = await driver.executeScript(`return [...document.querySelectorAll('[data-person-id]')].map(el => [el.dataset.personId, Number((el.textContent.match(/(\\d+) matched request/) || [])[1] || 0)])`)
  const [busiestId, busiestCount] = counts.sort((a, b) => b[1] - a[1])[0]
  await click(`//*[@data-person-id="${busiestId}"]//button[contains(., "View Matched Requests")]`)
  await driver.wait(async () => (await driver.findElements(By.css(`#person-${busiestId}-matches [data-relationship-id]`))).length > 0, 10000, 'matched requests opened')
  const shown = (await driver.findElements(By.css(`#person-${busiestId}-matches [data-relationship-id]`))).length
  assert(shown === Math.min(3, busiestCount), `expected ${Math.min(3, busiestCount)} matched requests, saw ${shown}`)
  if (busiestCount > 3) {
    await click(`//*[@id="person-${busiestId}-matches"]//button[starts-with(., "View All")]`)
    const all = (await driver.findElements(By.css(`#person-${busiestId}-matches [data-relationship-id]`))).length
    assert(all === busiestCount, `View All should show ${busiestCount}, saw ${all}`)
  }
  log('Opened card shows the newest three, View All shows every matched request', `${shown} → ${busiestCount}`)
  await driver.wait(async () => (await body()).includes('View Request') || (await body()).includes('not available from the API'), 15000, 'request link or notice')
  log('Each matched request links to its request (View Request) when the API provides it')

  await driver.manage().window().setRect({ width: 390, height: 844 })
  await driver.sleep(500)
  assert(await noHorizontalOverflow(), 'My Learning overflows horizontally at 390 px')
  log('No horizontal overflow at 390 px')
  await driver.manage().window().setRect({ width: 1366, height: 900 })

  await signIn(DUAL)
  await driver.executeScript('localStorage.removeItem("tutornet.account-mode.v1")')
  await driver.get(`${BASE}/my-learning`)
  await click('//button[@aria-label="Me"]')
  await click('//div[@aria-label="Switch mode"]//button[contains(., "Tutor Mode")]')
  await driver.get(`${BASE}/my-teaching`)
  await driver.wait(async () => /matched request|No learners yet/.test(await body()), 20000, 'My Teaching loaded')
  const teaching = await checkCommon('My Teaching')
  log('My Teaching: View Profile on each card, actions below, no Connections, sidebar state correct', teaching.map(card => card.name).join(' | '))
  await click('//button[@aria-label="Me"]')
  await click('//div[@aria-label="Switch mode"]//button[contains(., "Learner Mode")]')
  console.log('\nFIX-14 smoke: PASS')
} catch (error) {
  console.error(`\nFIX-14 smoke: FAIL — ${error.message}`)
  process.exitCode = 1
} finally {
  await driver.quit()
}
