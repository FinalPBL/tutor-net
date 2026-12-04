import test from 'node:test'
import assert from 'node:assert/strict'
import { BASE_URL, HEADLESS, RUN_ID } from '../config.js'
import { createDriver, browser } from './driver.js'
import { screenshot, writeEvidence } from './evidence.js'

// One test case = one fresh Chrome profile against the real stack. Evidence (expected,
// actual, observed /api traffic, final URL) is written for PASS and FAIL alike; a failure
// also gets a screenshot. Results are never retried or rewritten.
export function e2eTest(id, title, expected, steps, { timeout = 180_000 } = {}) {
  test(`${id} ${title}`, { concurrency: false, timeout }, async t => {
    let driver
    let b
    let failure
    const evidence = { id, title, expected, runId: RUN_ID, baseUrl: BASE_URL, headless: HEADLESS, startedAt: new Date().toISOString() }
    try {
      driver = await createDriver()
      evidence.browserVersion = (await driver.getCapabilities()).get('browserVersion')
      b = browser(driver)
      await b.go('/login')
      assert.deepEqual(await b.session(), { accessToken: 'absent', refreshToken: 'absent', mockAccount: null }, 'fresh context has no session')
      evidence.actual = await steps(b, driver)
      evidence.status = 'PASS'
      evidence.apiTraffic = await b.apiTraffic()
      evidence.finalUrl = await driver.getCurrentUrl()
    } catch (error) {
      failure = error
      evidence.status = 'FAIL'
      if (error?.safeEvidence) evidence.safe = error.safeEvidence
      evidence.error = error?.stack || String(error)
      if (driver) {
        try { evidence.screenshot = `screenshots/${id}.png`; t.diagnostic(`Screenshot: ${await screenshot(driver, id)}`) }
        catch (e) { t.diagnostic(`Screenshot unavailable: ${e.message}`) }
        try { evidence.apiTraffic = await (b ?? browser(driver)).apiTraffic(); evidence.finalUrl = await driver.getCurrentUrl() } catch { /* best effort */ }
      }
    } finally {
      evidence.finishedAt = new Date().toISOString()
      if (driver) await driver.quit().catch(e => { failure ||= e })
      await writeEvidence(id, evidence).catch(e => { failure ||= e })
    }
    if (failure) throw failure
  })
}

export const countApi = (traffic, method, path) => traffic.filter(r => r.method === method && r.path === path).length
