import assert from 'node:assert/strict'
import { E2E_PASSWORD } from '../config.js'
import { login, register } from '../pages/locators.js'
import { pace } from './pacer.js'

// UI login through the real form. `pace` keeps the suite under Identity's login limit.
export async function uiLogin(b, identifier, password = E2E_PASSWORD) {
  await b.go('/login')
  await b.type(login.identifier, identifier)
  await b.type(login.password, password)
  await pace('login')
  await b.click(login.submit)
}

export async function uiLoginSuccess(b, identifier, password = E2E_PASSWORD) {
  await uiLogin(b, identifier, password)
  await b.driver.wait(async () => (await b.path()) !== '/login', 15000, 'login did not leave /login')
  assert.equal(await b.path(), '/')
  const session = await b.session()
  assert.equal(session.accessToken, 'jwt', 'real JWT access token stored')
  assert.match(session.refreshToken, /^present/)
  assert.equal(session.mockAccount, null, 'no mock account for a real login')
  return session
}

export async function fillRegistration(b, { email, password, confirm = password, terms = true, unicode = false }) {
  await b.go('/register')
  await b.type(register.email, email)
  for (const [locator, value] of [[register.password, password], [register.confirm, confirm]]) {
    if (unicode) await b.setValue(locator, value)
    else await b.type(locator, value)
  }
  const checkbox = await b.el(register.terms)
  if ((await checkbox.isSelected()) !== terms) await checkbox.click()
}

export async function submitRegistration(b, { callsApi }) {
  if (callsApi) await pace('register')
  await b.click(register.submit)
}

export async function validity(b, locator) {
  const element = await b.el(locator)
  return b.driver.executeScript('const e = arguments[0]; return { valueMissing: e.validity.valueMissing, typeMismatch: e.validity.typeMismatch, focused: document.activeElement === e }', element)
}
