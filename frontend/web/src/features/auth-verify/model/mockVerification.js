import { mockDelay } from '@/shared/utils/mockDelay'

export const VERIFICATION_SCENARIOS = Object.freeze(['success', 'expired', 'invalid', 'failed'])

export function getMockScenario(search) {
  const scenario = new URLSearchParams(search).get('scenario')
  return VERIFICATION_SCENARIOS.includes(scenario) ? scenario : 'invalid'
}

export async function mockVerify(scenario) {
  await mockDelay(950)
  return VERIFICATION_SCENARIOS.includes(scenario) ? scenario : 'invalid'
}

export async function mockResend({ outcome = 'success' } = {}) {
  await mockDelay(650)
  if (outcome === 'failed') throw new Error('Mock resend failed')
}
