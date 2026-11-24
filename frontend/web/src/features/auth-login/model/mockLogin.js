import { tokenStore } from '@/shared/api'
import { mockDelay } from '@/shared/utils/mockDelay'
import { getMockAccounts, setActiveMockAccount, MOCK_ACCESS_TOKEN } from '@/features/auth-login/model/mockAccounts'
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
  tokenStore.set(MOCK_ACCESS_TOKEN, 'mock-refresh-token')
  activateAuthenticatedMockAccount()
  return { accessToken: MOCK_ACCESS_TOKEN, refreshToken: 'mock-refresh-token', userId: account.id }
}
