import assert from 'node:assert/strict'
import { countApi, e2eTest } from '../helpers/harness.js'
import { waitForVerificationLink } from '../helpers/backend.js'
import { fillRegistration, submitRegistration, uiLoginSuccess } from '../helpers/flows.js'
import { emailFor, E2E_PASSWORD, PROTECTED_INPUT, readProtectedAccount } from '../config.js'
import { profile, verify } from '../pages/locators.js'

const REGISTER = '/api/v1/auth/register'
const CONFIRM = '/api/v1/auth/verification/confirm'
const ME = '/api/v1/profiles/me'
const RESUME_REGISTERED = process.env.E2E_RESUME_REGISTERED === 'true'
const RESUME_VERIFIED = process.env.E2E_RESUME_VERIFIED === 'true'
const RESEND_VERIFICATION = process.env.E2E_RESEND_VERIFICATION === 'true'

e2eTest(
  'PRO-LOCAL-002',
  'fresh Web registration → Mailpit verification → Profile persistence',
  'A fresh local account is created through the real Web form, verified from the matching Mailpit message, logged in through the UI, and persists a Profile update after reload.',
  async b => {
    const account = PROTECTED_INPUT
      ? await readProtectedAccount()
      : { email: emailFor('local-profile'), password: E2E_PASSWORD }
    const { email, password } = account
    if (!RESUME_REGISTERED) {
      await fillRegistration(b, { email, password })
      await submitRegistration(b, { callsApi: true })
      await b.waitPath('/verify', 15000)
      await b.waitText(email)
    }

    let mail = null
    if (!RESUME_VERIFIED) {
      if (RESEND_VERIFICATION) {
        await b.go('/verify')
        await b.type(verify.emailInput, email)
        await b.click(verify.resend)
        await b.waitText('If this email belongs to an unverified account, a new verification email is on its way.')
      }
      try {
        mail = await waitForVerificationLink(email)
      } catch (error) {
        error.safeEvidence = { mailpitMatch: false, tokenPresent: false }
        throw error
      }
      await b.go(mail.url)
      try {
        await b.waitText('Email verified successfully', 15000)
      } catch (error) {
        error.safeEvidence = { mailpitMatch: true, tokenPresent: true, verificationUiSuccess: false }
        throw error
      }
      assert.equal(countApi(await b.apiTraffic(), 'POST', CONFIRM), 1, 'one verification request')
      await b.click(verify.continueSignIn)
    }
    await uiLoginSuccess(b, email, password)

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
    if (!RESUME_REGISTERED) assert.deepEqual(traffic.filter(r => r.path === REGISTER).map(r => r.status), [201])
    assert.ok(traffic.some(r => r.method === 'GET' && r.path === ME && r.status === 200), 'Profile GET succeeded')
    assert.equal(countApi(traffic, 'PATCH', ME), 1, 'one Profile PATCH succeeded')
    return {
      registration: RESUME_REGISTERED ? null : 201,
      verification: RESUME_VERIFIED ? null : 204,
      tokenPresent: mail ? Boolean(mail.token) : null,
      profilePatch: 200,
      profileReload: true,
      requests: traffic.filter(r => [REGISTER, CONFIRM, ME].includes(r.path)),
    }
  },
)
