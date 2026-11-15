import { tokenStore } from '@/shared/api'
import { mockDelay } from '@/shared/utils/mockDelay'
import { getMockAccounts, setActiveMockAccount } from '@/features/auth-login/model/mockAccounts'
import { activateAuthenticatedMockAccount } from '@/entities/onboarding'

// Development-only mock login.
// Never contacts the backend. Never persists real credentials.
// Removed from production bundles via import.meta.env.DEV guard in LoginForm.
export async function mockLogin({ identifier, password }) {
  await mockDelay(400)
  const account = getMockAccounts().find(
    a => a.identifier === identifier && a.password === password
  )
  if (!account) {
    throw new Error('Invalid mock credentials')
  }
  const accountId = account.identifier.startsWith('learner@') ? 'learner' : 'tutor'
  setActiveMockAccount(accountId)
  tokenStore.set('mock-access-token', 'mock-refresh-token')
  activateAuthenticatedMockAccount()
  return { accessToken: 'mock-access-token', refreshToken: 'mock-refresh-token', userId: account.id }
}
