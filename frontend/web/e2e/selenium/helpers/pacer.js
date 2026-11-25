// Identity rate limits are per client IP and per fixed minute window
// (AuthenticationRateLimitFilter: login/confirm 20/min, register/resend/reset 5/min).
// Through the Vite proxy every request comes from 127.0.0.1, so the suite paces its own
// calls (UI and fixtures) below those limits. State is a file because node:test runs each
// test file in its own process (sequentially, --test-concurrency=1).
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { RUN_DIR } from '../config.js'

export const BUDGET = Object.freeze({ register: 4, resend: 4, login: 15, confirm: 15 })
const file = () => resolve(RUN_DIR, '.rate-pacer.json')
const minute = () => Math.floor(Date.now() / 60000)
const sleep = ms => new Promise(r => setTimeout(r, ms))

function read() {
  try { return JSON.parse(readFileSync(file(), 'utf8')) } catch { return {} }
}

// Reserve one call in `scope`; waits for the next minute window when the budget is used.
export async function pace(scope, count = 1) {
  const limit = BUDGET[scope]
  if (!limit) throw new Error(`Unknown rate scope ${scope}`)
  for (;;) {
    const state = read()
    const now = minute()
    const entry = state[scope]?.minute === now ? state[scope] : { minute: now, used: 0 }
    if (entry.used + count <= limit) {
      state[scope] = { minute: now, used: entry.used + count }
      mkdirSync(RUN_DIR, { recursive: true })
      writeFileSync(file(), JSON.stringify(state))
      return
    }
    const wait = (now + 1) * 60000 - Date.now() + 1500
    console.log(`# pacing ${scope}: waiting ${Math.ceil(wait / 1000)}s for the next rate-limit window`)
    await sleep(wait)
  }
}
