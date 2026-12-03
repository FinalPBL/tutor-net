// One-off browser smoke for real-time chat on two independent accounts (not part of the regression suite).
//   node e2e/selenium/smoke/messaging-realtime-smoke.mjs <learnerEmail> <tutorEmail> <unmatchedEmail>
// Needs Identity, Marketplace and Messaging :8092 on a real Firebase project (FIREBASE_ENABLED=true)
// behind the local edge, and Vite :5173 with VITE_FIREBASE_API_KEY / VITE_FIREBASE_PROJECT_ID set.
// The learner and tutor must be matched (an accepted offer). Writes real messages; deletes nothing.
import { Builder, By, until } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const [LEARNER, TUTOR, OTHER] = process.argv.slice(2)
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const browser = () => new Builder().forBrowser('chrome').setChromeOptions(new chrome.Options()
  .addArguments('--headless=new', '--window-size=1280,1000', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'chat-smoke-')), 'profile')}`)).build()
const xpText = text => By.xpath(`//ol[contains(@class,'messaging-messages')]//*[normalize-space()=${JSON.stringify(text)}]`)

async function login(d, email) {
  await d.get(`${BASE}/login`)
  await d.findElement(By.id('identifier')).sendKeys(email)
  await d.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await d.findElement(By.css('button[type="submit"]')).click()
  await d.wait(async () => !(await d.getCurrentUrl()).includes('/login'), 15000, `${email} signed in`)
}
async function openFirstConversation(d) {
  await d.get(`${BASE}/messaging`)
  const row = await d.wait(until.elementLocated(By.css('button.messaging-conversation')), 20000, 'conversation listed')
  await row.click()
  try {
    await d.wait(async () => { const [box] = await d.findElements(By.id('chat-message')); return box && box.isEnabled() }, 30000, 'chat connected (Firebase sign-in)')
  } catch (error) {
    console.log('page:', (await d.findElement(By.css('main')).getText()).slice(0, 400).replace(/\n/g, ' | '))
    throw error
  }
}
async function send(d, text) {
  const box = d.findElement(By.id('chat-message'))
  await box.sendKeys(text)
  await d.findElement(By.css('button[aria-label="Send message"]')).click()
}
const seen = (d, text, ms, label) => d.wait(async () => (await d.findElements(xpText(text))).length === 1, ms, label)

const a = await browser(), b = await browser()
try {
  await Promise.all([login(a, LEARNER), login(b, TUTOR)])
  await Promise.all([openFirstConversation(a), openFirstConversation(b)])
  log('both accounts opened the same matched conversation; chat connected')

  const m1 = `learner→tutor ${Date.now()}`
  await send(a, m1)
  let t0 = Date.now()
  await seen(b, m1, 15000, 'tutor receives without reload')
  log('learner → tutor delivered live', `${Date.now() - t0} ms`)
  const m2 = `tutor→learner ${Date.now()}`
  await send(b, m2)
  t0 = Date.now()
  await seen(a, m2, 15000, 'learner receives without reload')
  log('tutor → learner delivered live', `${Date.now() - t0} ms`)
  if ((await a.findElements(By.css('li.messaging-message.is-outgoing'))).length === 0) throw new Error('no outgoing bubble on the sender side')

  // Offline: the send waits as pending (the mutation pauses) and goes out once back online, once.
  await a.setNetworkConditions({ offline: true, latency: 0, download_throughput: 0, upload_throughput: 0 })
  const m4 = `offline ${Date.now()}`
  await send(a, m4)
  await a.wait(until.elementLocated(By.css('li.messaging-message.is-pending')), 10000, 'offline message pending')
  await new Promise(r => setTimeout(r, 3000))
  if ((await b.findElements(xpText(m4))).length) throw new Error('offline message reached the peer while offline')
  await a.setNetworkConditions({ offline: false, latency: 0, download_throughput: -1, upload_throughput: -1 })
  await seen(b, m4, 30000, 'offline message delivered after reconnect')
  log('offline send stays pending, delivered once after reconnect')

  // Delivery failure and retry: the send request itself fails (blocked), the bubble offers Retry, and
  // the retry (same message id) reaches the other account exactly once.
  await a.sendDevToolsCommand('Network.enable', {})
  await a.sendDevToolsCommand('Network.setBlockedURLs', { urls: ['*/api/v1/conversations/*/messages'] })
  const m3 = `retry ${Date.now()}`
  await send(a, m3)
  const retry = await a.wait(until.elementLocated(By.xpath("//li[contains(@class,'is-failed')]//button[normalize-space()='Retry']")), 30000, 'failed message offers Retry')
  log('failed send marked Not sent with Retry')
  await a.sendDevToolsCommand('Network.setBlockedURLs', { urls: [] })
  await retry.click()
  await seen(b, m3, 30000, 'retried message delivered')
  await new Promise(r => setTimeout(r, 2000))
  if ((await b.findElements(xpText(m3))).length !== 1 || (await a.findElements(xpText(m3))).length !== 1) throw new Error('retried message duplicated')
  if ((await a.findElements(By.css('li.messaging-message.is-failed'))).length) throw new Error('failed marker left after retry')
  log('Retry delivered once, no duplicate')

  // Session lifecycle: after Log out, another (unmatched) account in the same browser sees none of it.
  await a.findElement(By.css('header button[aria-haspopup="menu"]')).click()
  await a.findElement(By.xpath("//button[@role='menuitem' and normalize-space()='Log out']")).click()
  await a.wait(async () => (await a.getCurrentUrl()).includes('/login'), 10000, 'logged out')
  await a.get(`${BASE}/messaging`)
  await a.wait(async () => (await a.getCurrentUrl()).includes('/login'), 10000, 'messaging needs sign-in after logout')
  await login(a, OTHER)
  await a.get(`${BASE}/messaging`)
  await a.wait(until.elementLocated(By.css('section.messaging-list')), 15000)
  await new Promise(r => setTimeout(r, 4000))
  const leaked = (await a.findElements(xpText(m1))).length + (await a.findElements(By.css('button.messaging-conversation'))).length
  if (leaked) throw new Error('previous account\'s conversation visible after switching account')
  log('logout clears chat; the next account sees no previous conversation')
  console.log('SMOKE PASS')
} catch (error) {
  console.log('SMOKE FAIL:', error.message)
  process.exitCode = 1
} finally {
  await Promise.all([a.quit(), b.quit()])
}
