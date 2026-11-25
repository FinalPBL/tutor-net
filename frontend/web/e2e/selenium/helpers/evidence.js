import { mkdir, writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { RUN_DIR } from '../config.js'

// Evidence must never contain credentials: JWTs, 43-char action/refresh tokens and
// password values are replaced before anything is written to disk.
const JWT = /eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/g
const TOKEN43 = /(?<![A-Za-z0-9_-])[A-Za-z0-9_-]{43}(?![A-Za-z0-9_-])/g
const SECRET_KEYS = /password|token|authorization|secret/i

export function redact(value, key = '') {
  if (value === null || value === undefined) return value
  if (typeof value === 'string') {
    if (SECRET_KEYS.test(key) && !/^(present|absent|null|jwt|redacted)/i.test(value)) return `[REDACTED len=${value.length}]`
    return value.replace(JWT, '[REDACTED-JWT]').replace(TOKEN43, '[REDACTED-TOKEN]')
  }
  if (Array.isArray(value)) return value.map(item => redact(item, key))
  if (typeof value === 'object') return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, redact(v, k)]))
  return value
}

export async function writeEvidence(id, evidence) {
  const directory = resolve(RUN_DIR, 'evidence')
  await mkdir(directory, { recursive: true })
  await writeFile(resolve(directory, `${id}.json`), JSON.stringify(redact(evidence), null, 2))
}

export async function screenshot(driver, id) {
  const directory = resolve(RUN_DIR, 'screenshots')
  await mkdir(directory, { recursive: true })
  const path = resolve(directory, `${id}.png`)
  await writeFile(path, await driver.takeScreenshot(), 'base64')
  return path
}
