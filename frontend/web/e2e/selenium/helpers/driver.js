import { Builder, By, logging, until } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import { BASE_URL, HEADLESS } from '../config.js'

export const WAIT_MS = 10_000

// Fresh temporary Chrome profile per test = fresh browser context (no storage, no
// session). Unlike the mock-era framework, real /api traffic is NOT blocked.
export async function createDriver() {
  const options = new chrome.Options().addArguments('--window-size=1440,1000', '--no-first-run', '--disable-search-engine-choice-screen')
  if (HEADLESS) options.addArguments('--headless=new')
  const preferences = new logging.Preferences()
  preferences.setLevel(logging.Type.PERFORMANCE, logging.Level.ALL)
  options.setLoggingPrefs(preferences)
  const builder = new Builder().forBrowser('chrome').setChromeOptions(options)
  if (process.env.CHROMEDRIVER_PATH) builder.setChromeService(new chrome.ServiceBuilder(process.env.CHROMEDRIVER_PATH))
  const driver = await builder.build()
  try {
    await driver.manage().setTimeouts({ implicit: 0, pageLoad: 30_000, script: 20_000 })
    await driver.sendDevToolsCommand('Network.enable', {})
    return driver
  } catch (error) {
    await driver.quit().catch(() => {})
    throw error
  }
}

// Browser-side page helpers bound to one driver.
export function browser(driver) {
  const self = {
    driver,
    async go(path) { await driver.get(new URL(path, BASE_URL).href) },
    async path() { return new URL(await driver.getCurrentUrl()).pathname },
    async url() { return driver.getCurrentUrl() },
    async text() { return driver.findElement(By.css('body')).getText() },
    async waitText(needle, ms = WAIT_MS) {
      const ok = await driver.wait(async () => (await self.text()).includes(needle), ms).then(() => true, () => false)
      if (!ok) throw new Error(`Text not found: "${needle}" on ${await driver.getCurrentUrl()}`)
    },
    async waitPath(path, ms = WAIT_MS) {
      await driver.wait(async () => (await self.path()) === path, ms, `Expected route ${path}, got ${await driver.getCurrentUrl()}`)
    },
    async el(locator) {
      const element = await driver.wait(until.elementLocated(locator), WAIT_MS)
      await driver.wait(until.elementIsVisible(element), WAIT_MS)
      return element
    },
    async click(locator) {
      const element = await self.el(locator)
      await driver.wait(until.elementIsEnabled(element), WAIT_MS)
      await element.click()
    },
    async type(locator, value) {
      const element = await self.el(locator)
      await element.clear()
      if (value) await element.sendKeys(value)
    },
    // ChromeDriver sendKeys cannot type non-BMP characters (emoji); set the value through
    // the native setter and dispatch `input`, exactly like a React-controlled input expects.
    async setValue(locator, value) {
      const element = await self.el(locator)
      await driver.executeScript(`
        const [el, value] = arguments;
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, value);
        el.dispatchEvent(new Event('input', { bubbles: true }));`, element, value)
    },
    storage(key) { return driver.executeScript('return localStorage.getItem(arguments[0])', key) },
    async session() {
      const [access, refresh, mock] = await Promise.all(['access_token', 'refresh_token', 'tutornet.mock.active-account.v1'].map(self.storage))
      const kind = v => (v === null ? 'absent' : /^eyJ[^.]+\.[^.]+\.[^.]+$/.test(v) ? 'jwt' : `other(len=${v.length})`)
      return { accessToken: kind(access), refreshToken: refresh === null ? 'absent' : `present(len=${refresh.length})`, mockAccount: mock }
    },
    // Adds latency so pending UI states and in-flight races are observable.
    latency(ms) {
      return driver.sendDevToolsCommand('Network.emulateNetworkConditions', { offline: false, latency: ms, downloadThroughput: -1, uploadThroughput: -1 })
    },
    // /api traffic observed by Chrome (method, path, status), from the performance log.
    async apiTraffic({ includeOptions = false } = {}) {
      const entries = (await driver.manage().logs().get(logging.Type.PERFORMANCE)).map(e => JSON.parse(e.message).message)
      self._log = [...(self._log ?? []), ...entries]
      const requests = new Map()
      for (const { method, params } of self._log) {
        if (method === 'Network.requestWillBeSent' && new URL(params.request.url).pathname.startsWith('/api/')) {
          requests.set(params.requestId, {
            method: params.request.method,
            path: new URL(params.request.url).pathname,
            status: null,
            startedAt: params.timestamp,
            originPresent: Object.keys(params.request.headers ?? {}).some(key => key.toLowerCase() === 'origin'),
          })
        }
        if (method === 'Network.responseReceived' && requests.has(params.requestId)) {
          const request = requests.get(params.requestId)
          const headers = Object.fromEntries(Object.entries(params.response.headers ?? {})
            .filter(([key]) => ['content-type', 'server', 'access-control-allow-origin', 'www-authenticate', 'x-correlation-id', 'x-request-id'].includes(key.toLowerCase()))
            .map(([key, value]) => [key.toLowerCase(), value]))
          request.status = params.response.status
          request.durationMs = request.startedAt && params.timestamp
            ? Math.round((params.timestamp - request.startedAt) * 1000)
            : null
          request.contentType = headers['content-type'] ?? null
          request.server = headers.server ?? null
          request.acao = headers['access-control-allow-origin'] ?? null
          request.wwwAuthenticate = headers['www-authenticate'] ?? null
          request.correlationId = headers['x-correlation-id'] ?? null
          request.requestId = headers['x-request-id'] ?? null
          delete request.startedAt
        }
      }
      return [...requests.values()].filter(r => includeOptions || r.method !== 'OPTIONS')
    },
  }
  return self
}
