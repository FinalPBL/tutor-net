import assert from 'node:assert/strict'
import { countApi, e2eTest } from '../helpers/harness.js'
import { readProtectedAccount } from '../config.js'
import { uiLoginSuccess } from '../helpers/flows.js'
import { profile } from '../pages/locators.js'

const ME = '/api/v1/profiles/me'

e2eTest(
  'PRO-LOCAL-001',
  'protected fixture login → Profile update → reload',
  'The approved existing synthetic account logs in through the real UI, updates Profile through Gateway, and retains the update after reload.',
  async b => {
    const account = await readProtectedAccount()
    await uiLoginSuccess(b, account.email, account.password)
    await b.go('/me')
    await b.waitText('Edit Profile', 15000)
    await b.click(profile.edit)

    const name = `Local E2E ${Date.now()}`
    await b.type(profile.name, name)
    await b.click(profile.save)
    await b.waitText('Profile updated.', 15000)
    await b.driver.navigate().refresh()
    await b.waitText(name, 15000)

    const traffic = await b.apiTraffic()
    assert.ok(traffic.some(r => r.method === 'GET' && r.path === ME && r.status === 200), 'Profile GET succeeded')
    assert.equal(countApi(traffic, 'PATCH', ME), 1, 'one Profile PATCH succeeded')
    assert.equal(await b.path(), '/me')
    return { login: 'ui', profilePatch: 200, profileReload: true, profilePath: ME }
  },
)
