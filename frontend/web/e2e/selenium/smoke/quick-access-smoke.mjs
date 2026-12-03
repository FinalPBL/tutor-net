// One-off browser smoke for UI-11 Navbar Quick Access (not part of the regression suite).
//   node e2e/selenium/smoke/quick-access-smoke.mjs <email>
// Needs Identity, Notification :8087 and Messaging :8092 behind the local edge and Vite :5173.
// The account should have notifications and at least one conversation. Opening a notification
// marks it read (as on the full page); nothing is deleted.
import { Builder, By, Key, until } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { E2E_PASSWORD } from '../config.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

const BASE = 'http://localhost:5173'
const [EMAIL] = process.argv.slice(2)
const log = (step, value = '') => console.log(`✓ ${step}${value ? ` — ${value}` : ''}`)
const d = await new Builder().forBrowser('chrome').setChromeOptions(new chrome.Options()
  .addArguments('--headless=new', '--window-size=1280,900', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'quick-smoke-')), 'profile')}`)).build()
const button = label => d.findElement(By.css(`header nav[aria-label="Account"] button[aria-label="${label}"]`))
const dialogs = () => d.findElements(By.css('header [role="dialog"]'))
const dialog = name => d.wait(until.elementLocated(By.css(`header [role="dialog"][aria-label="${name}"]`)), 5000, `${name} popover`)
const closed = label => d.wait(async () => (await dialogs()).length === 0, 3000, `${label} closed`)
const url = () => d.getCurrentUrl()
const fail = message => { throw new Error(message) }

try {
  await d.get(`${BASE}/login`)
  await d.findElement(By.id('identifier')).sendKeys(EMAIL)
  await d.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await d.findElement(By.css('button[type="submit"]')).click()
  await d.wait(async () => !(await url()).includes('/login'), 15000, 'signed in')
  const start = await url()

  // Notifications: popover, not a page change; real list; All/Unread.
  await button('Notifications').click()
  const notifications = await dialog('Notifications')
  if ((await url()) !== start) fail('Notifications changed the page')
  const rect = await notifications.getRect()
  if (rect.y + rect.height > 900 - 24) fail('taller than the viewport')
  await d.wait(async () => (await notifications.findElements(By.css('li[data-notification-id]'))).length > 0, 15000, 'real notifications listed')
  const total = (await notifications.findElements(By.css('li[data-notification-id]'))).length
  await notifications.findElement(By.xpath('.//button[@role="tab" and normalize-space()="Unread"]')).click()
  const unreadRows = (await notifications.findElements(By.css('li[data-notification-id]'))).length
  await notifications.findElement(By.xpath('.//button[@role="tab" and normalize-space()="All"]')).click()
  log('Notifications popover, URL unchanged', `${Math.round(rect.width)}px, ${total} shown, ${unreadRows} unread on the Unread tab`)

  // ESC closes and returns focus; pressing again opens; the same button closes.
  await d.actions().sendKeys(Key.ESCAPE).perform()
  await closed('ESC')
  if ((await (await d.switchTo().activeElement()).getAttribute('aria-label')) !== 'Notifications') fail('focus not returned')
  await button('Notifications').click(); await dialog('Notifications')
  await button('Notifications').click(); await closed('toggle')
  log('ESC (focus back to the button) and pressing again close it')

  // One popover at a time: Messaging replaces Notifications. Outside click closes.
  await button('Notifications').click(); await dialog('Notifications')
  await button('Messaging').click()
  await dialog('Messaging')
  if ((await dialogs()).length !== 1) fail('two popovers open')
  await d.findElement(By.css('header img[alt="TutorNET"]')).click(); await closed('outside click')
  log('Only one popover open; outside click closes')

  // Messaging: real conversations, search, opening one.
  await button('Messaging').click()
  const chat = await dialog('Messaging')
  const rows = By.css('ul[aria-label="Recent conversations"] li > button')
  await d.wait(async () => (await chat.findElements(rows)).length > 0, 20000, 'real conversations listed')
  const count = (await chat.findElements(rows)).length
  const search = chat.findElement(By.css('input[type="search"]'))
  await search.sendKeys('zzz-no-such-person')
  await d.wait(async () => (await chat.findElements(rows)).length === 0, 3000, 'search filters out')
  await search.sendKeys(Key.chord(Key.COMMAND, "a"), Key.BACK_SPACE)
  await d.wait(async () => (await chat.findElements(rows)).length === count, 5000, 'search cleared')
  const first = (await chat.findElements(rows))[0]
  await first.click()
  await d.wait(async () => (await url()).includes('/messaging?c='), 5000, 'conversation opened')
  await closed('after opening a conversation')
  const pane = await d.wait(until.elementLocated(By.css('section[aria-label^="Conversation with "]')), 15000, 'chat pane')
  const name = (await pane.getAttribute('aria-label')).replace('Conversation with ', '')
  log('Messaging popover: conversations, search, opens the conversation', `${count} listed, opened "${name}"`)

  // Expand icon → full page. Then a notification deep link.
  await button('Notifications').click()
  await (await dialog('Notifications')).findElement(By.css('button[aria-label="Open Notifications page"]')).click()
  await d.wait(async () => (await url()).endsWith('/notifications'), 5000, 'full Notifications page')
  await closed('after expand')
  log('Expand icon opens the full Notifications page')

  await button('Notifications').click()
  const panel = await dialog('Notifications')
  await d.wait(async () => (await panel.findElements(By.css('li[data-notification-id] > button'))).length > 0, 10000, 'a linked notification')
  // The list can re-render on a poll between find and click: click the current first row.
  await d.executeScript("document.querySelector('header [role=dialog] li[data-notification-id] > button').click()")
  await d.wait(async () => !(await url()).endsWith('/notifications'), 5000, 'deep link followed')
  await closed('after deep link')
  log('Notification deep link', new URL(await url()).pathname)

  // Polling is shared: with the popover open on the Notifications page, list reads stay one per poll.
  await d.get(`${BASE}/notifications`)
  await d.wait(until.elementLocated(By.css('ul[aria-label="Notification list"]')), 15000, 'page list')
  await button('Notifications').click(); await dialog('Notifications')
  await d.executeScript('performance.clearResourceTimings()')
  await d.sleep(21000)
  const reads = await d.executeScript("return performance.getEntriesByType('resource').filter(e => /\\/api\\/v1\\/notifications\\?/.test(e.name)).length")
  if (reads > 3) fail(`${reads} list reads in 21 s`)
  log('Page and popover share one list poll', `${reads} list reads in 21 s (10 s interval)`)

  // Shared anchor: both popovers take the right sidebar's box (the rendered rail, or its standard
  // position on two-column pages and Messaging) and never cover the center column.
  const box = () => d.executeScript(`const r = document.querySelector('header [role=dialog]').getBoundingClientRect(); return [r.left, r.top, r.width, r.bottom].map(Math.round)`)
  const threeColumn = {}
  for (const [path, size] of [['/', [1280, 900]], ['/notifications', [1280, 900]], ['/messaging', [1280, 900]], ['/', [1600, 1000]], ['/', [1024, 800]]]) {
    await d.manage().window().setRect({ width: size[0], height: size[1] })
    await d.get(`${BASE}${path}`)
    await d.wait(until.elementLocated(By.css('header nav[aria-label="Account"] button[aria-label="Notifications"]')), 15000, 'header')
    await d.sleep(1500)
    const layout = await d.executeScript(`const rail = document.querySelector('.home-layout [data-layout-slot="right"]'), main = document.querySelector('.home-layout main, main')
      const r = rail?.getBoundingClientRect(), m = main.getBoundingClientRect()
      return { rail: r && r.width ? [r.left, r.top, r.width].map(Math.round) : null, mainRight: Math.round(m.right), height: innerHeight, scroll: document.documentElement.scrollWidth - document.documentElement.clientWidth }`)
    await button('Notifications').click(); await dialog('Notifications')
    const n = await box()
    await button('Messaging').click(); await dialog('Messaging')
    const m = await box()
    await button('Messaging').click(); await closed('toggle')
    if (n.slice(0, 3).join() !== m.slice(0, 3).join()) fail(`${path}: anchors differ ${n} / ${m}`)
    if (layout.rail && (Math.abs(n[0] - layout.rail[0]) > 1 || Math.abs(n[2] - layout.rail[2]) > 1 || Math.abs(n[1] - layout.rail[1]) > 1)) fail(`${path}: not on the rail ${n} vs ${layout.rail}`)
    // Three columns: left of the rail is the center column. Two-column pages and Messaging take the
    // same standard rail box as a three-column page of that size (no column is added).
    if (layout.rail && n[0] < layout.mainRight) fail(`${path}: covers the center column (${n[0]} < ${layout.mainRight})`)
    if (layout.rail) threeColumn[size[0]] = n.slice(0, 3).join()
    else if (threeColumn[size[0]] !== n.slice(0, 3).join()) fail(`${path}: ${n} is not the standard rail ${threeColumn[size[0]]}`)
    if (n[3] > layout.height - 23) fail(`${path}: past the viewport`)
    if (layout.scroll > 0) fail(`${path}: horizontal overflow`)
    log(`Shared anchor ${path} @${size[0]}`, `x ${n[0]} y ${n[1]} w ${n[2]}${layout.rail ? ` = rail ${layout.rail}` : ' (standard rail position)'}${layout.rail ? `, center ends ${layout.mainRight}` : ''}`)
  }

  // Small screens: the button opens the full page.
  await d.manage().window().setRect({ width: 500, height: 900 })
  await d.get(`${BASE}/`)
  await d.wait(until.elementLocated(By.css('header nav[aria-label="Account"] button[aria-label="Messaging"]')), 15000, 'header on mobile')
  await button('Messaging').click()
  await d.wait(async () => (await url()).endsWith('/messaging'), 5000, 'full Messaging page on mobile')
  if ((await dialogs()).length) fail('popover on mobile')
  log('Mobile (500px) opens the full page')
} finally {
  await d.quit()
}
