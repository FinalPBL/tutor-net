// One-off browser smoke for FIX-15 (global layout and scroll). Read-only: changes no data.
//   [E2E_BROWSER=safari] node e2e/selenium/smoke/layout-smoke.mjs <LEARNER email> <TUTOR email> <ADMIN email> [--report]
// Use a LEARNER-only and a TUTOR-only account so each opens in its own mode.
// For every signed-in route and viewport it scrolls to the bottom and checks: the navbar stays
// visible, side rails stay pinned below the navbar and never run past the viewport (a rail taller
// than the viewport scrolls on its own), no horizontal overflow, and no more than one visible
// scrollable area besides the page itself (rails, Messaging panes and the admin nav are expected).
// --report prints the measurements without failing.
import { Builder, By } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { E2E_PASSWORD } from '../config.js'

const BASE = 'http://localhost:5173'
const args = process.argv.slice(2)
const REPORT = args.includes('--report')
const [LEARNER, TUTOR, ADMIN] = args.filter(arg => !arg.startsWith('--'))
if (!LEARNER || !TUTOR || !ADMIN) throw new Error('usage: layout-smoke.mjs <LEARNER email> <TUTOR email> <ADMIN email> [--report]')

const VIEWPORTS = [[1440, 900], [1024, 700], [800, 600], [390, 844]]
const ROUTES = {
  learner: ['/', '/network', '/my-requests', '/my-learning', '/learn/find-tutors', '/messaging', '/notifications', '/me', '/become-a-tutor', '/learn/complete-profile'],
  tutor: ['/', '/find-requests', '/my-applications', '/my-teaching', '/messaging', '/me'],
  admin: ['/admin', '/admin/users', '/admin/tutors', '/admin/subjects', '/admin/moderation'],
}

// E2E_BROWSER=safari runs it in Safari (needs Develop → Allow Remote Automation); Chrome by default.
const BROWSER = process.env.E2E_BROWSER || 'chrome'
const driver = await new Builder().forBrowser(BROWSER)
  .setChromeOptions(new chrome.Options().addArguments('--headless=new', `--user-data-dir=${join(mkdtempSync(join(tmpdir(), 'layout-smoke-')), 'profile')}`)).build()
const path = async () => new URL(await driver.getCurrentUrl()).pathname
async function signIn(email) {
  await driver.manage().window().setRect({ width: 1440, height: 900 })
  await driver.get(`${BASE}/login`)
  await driver.executeScript('localStorage.clear(); sessionStorage.clear()')
  await driver.get(`${BASE}/login`)
  await driver.findElement(By.id('identifier')).sendKeys(email)
  await driver.findElement(By.css('input[type="password"]')).sendKeys(E2E_PASSWORD)
  await driver.findElement(By.css('button[type="submit"]')).click()
  await driver.wait(async () => (await path()) !== '/login', 30000, `signed in as ${email}`)
}

// Measured in the page after scrolling the document to the bottom.
const MEASURE = `
  const vh = window.innerHeight, vw = document.documentElement.clientWidth
  const header = document.querySelector('header')
  const headerRect = header?.getBoundingClientRect()
  const headerBottom = headerRect ? Math.max(0, headerRect.bottom) : 0
  const visible = el => { const r = el.getBoundingClientRect(); const s = getComputedStyle(el); return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden' }
  const rails = [...document.querySelectorAll('[data-layout-slot="left"], [data-layout-slot="right"]')].filter(visible).map(el => {
    const r = el.getBoundingClientRect(), s = getComputedStyle(el)
    const box = el.querySelector(':scope > [data-rail-scroll]') ?? el
    return { slot: el.dataset.layoutSlot, top: Math.round(r.top), bottom: Math.round(r.bottom), position: s.position, overflowY: getComputedStyle(box).overflowY, scrolls: /(auto|scroll)/.test(getComputedStyle(box).overflowY) }
  })
  const scrollers = [...document.querySelectorAll('body *')].filter(el => {
    const s = getComputedStyle(el)
    return /(auto|scroll)/.test(s.overflowY) && el.scrollHeight > el.clientHeight + 1 && visible(el) && el.clientHeight > 40
  }).map(el => (el.dataset.scrollRegion || el.dataset.layoutSlot || (el.closest('[data-layout-slot]') ? 'rail' : null) || el.getAttribute('aria-label') || el.tagName.toLowerCase() + '.' + String(el.className).split(' ').slice(0, 3).join('.')))
  return {
    docScrolls: document.documentElement.scrollHeight > vh + 1,
    headerTop: headerRect ? Math.round(headerRect.top) : null,
    headerBottom: Math.round(headerBottom),
    hOverflow: document.documentElement.scrollWidth - vw,
    wide: [...document.querySelectorAll('body *')].filter(el => visible(el) && el.getBoundingClientRect().right > vw + 1).slice(-1).map(el => el.tagName.toLowerCase() + '.' + String(el.className).split(' ').slice(0, 4).join('.')),
    workspace: Boolean(document.querySelector('[data-layout-variant="workspace"]')),
    rails, scrollers, vh,
  }`

const problems = []
async function audit(role, route) {
  for (const [width, height] of VIEWPORTS) {
    await driver.manage().window().setRect({ width, height })
    await driver.get(`${BASE}${route}`)
    await driver.sleep(1800)
    await driver.executeScript('window.scrollTo(0, document.documentElement.scrollHeight)')
    await driver.sleep(300)
    const m = await driver.executeScript(MEASURE)
    const issues = []
    if (m.headerTop !== null && m.headerTop < 0) issues.push(`navbar scrolled away (top ${m.headerTop})`)
    if (m.hOverflow > 1) issues.push(`horizontal overflow ${m.hOverflow}px (${m.wide.join(', ')})`)
    if ((m.workspace && width >= 768 || route === '/messaging') && m.docScrolls) issues.push('viewport page scrolls the document as well as its own panes (double scrollbar)')
    for (const rail of m.rails) {
      if (rail.position !== 'sticky') continue // workspace and mobile rails are in the normal flow
      if (rail.top < m.headerBottom - 1) issues.push(`${rail.slot} rail hidden under navbar (top ${rail.top})`)
      if (rail.bottom > m.vh + 1 && !rail.scrolls) issues.push(`${rail.slot} rail cut off (bottom ${rail.bottom} > ${m.vh}) and cannot scroll`)
    }
    const extra = m.scrollers.filter(name => !/^(left|right|center|rail)$|Conversations|Messages|admin|Profile side panel/i.test(name))
    if (extra.length) issues.push(`extra scroll areas: ${extra.join(', ')}`)
    const line = `${role.padEnd(7)} ${route.padEnd(24)} ${`${width}x${height}`.padEnd(9)} rails=${m.rails.map(r => `${r.slot}:${r.position}${r.scrolls ? '+scroll' : ''}[${r.top},${r.bottom}]`).join(' ') || '-'}`
    console.log(`${issues.length ? '✗' : '✓'} ${line}${issues.length ? `  — ${issues.join('; ')}` : ''}`)
    if (issues.length) problems.push(`${role} ${route} ${width}x${height}: ${issues.join('; ')}`)
  }
}

// Dropdown over a scrolled page: the account menu opens below the sticky navbar, inside the viewport.
async function dropdown(role, route) {
  await driver.manage().window().setRect({ width: 1440, height: 900 })
  await driver.get(`${BASE}${route}`)
  await driver.sleep(1500)
  await driver.executeScript('window.scrollTo(0, document.documentElement.scrollHeight / 2)')
  const button = (await driver.findElements(By.css('header button[aria-label="Me"], header button[aria-haspopup="menu"]')))[0]
  if (!button) { console.log(`- ${role} ${route}: no account menu button`); return }
  await button.click()
  const menu = await driver.wait(async () => (await driver.findElements(By.css('[role="menu"]')))[0], 5000, 'account menu')
  const rect = await driver.executeScript('const r = arguments[0].getBoundingClientRect(); return { top: r.top, bottom: r.bottom, right: r.right, vh: innerHeight, vw: document.documentElement.clientWidth, header: document.querySelector("header").getBoundingClientRect().top }', menu)
  const ok = rect.top >= 0 && rect.bottom <= rect.vh && rect.right <= rect.vw && rect.header === 0
  console.log(`${ok ? '✓' : '✗'} ${role} ${route} account menu over scrolled page`)
  if (!ok) problems.push(`${role} ${route}: account menu outside the viewport or navbar moved ${JSON.stringify(rect)}`)
  await button.click()
}

try {
  for (const [role, email] of [['learner', LEARNER], ['tutor', TUTOR], ['admin', ADMIN]]) {
    await signIn(email)
    for (const route of ROUTES[role]) await audit(role, route)
    await dropdown(role, ROUTES[role][role === 'admin' ? 1 : 2])
  }
  console.log(problems.length ? `\nlayout smoke: ${problems.length} problem(s)` : '\nlayout smoke: PASS')
  if (problems.length && !REPORT) process.exitCode = 1
} catch (error) {
  console.error(`\nlayout smoke: FAIL — ${error.message}`)
  process.exitCode = 1
} finally {
  await driver.quit()
}
