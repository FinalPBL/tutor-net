import { mockDelay } from '@/shared/utils/mockDelay'

// UI preview only. Never accepts or persists passwords and never creates a session.
export async function mockRegister({ email }) {
  await mockDelay(650)
  return { email }
}
