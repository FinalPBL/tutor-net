import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { api, tokenStore } from '@/shared/api/client'
import { login, logout } from '@/entities/session/api/sessionApi'
import { getCurrentIdentity } from '@/entities/session/api/identityApi'
import { getMyProfile, updateMyProfile } from '@/entities/profile/api/profileApi'
import { createOpportunity, getMyOpportunities } from '@/entities/opportunity/api/opportunityApi'
import { createOpportunity as createTutorRequestOpportunity } from '@/features/create-tutor-request/api/createOpportunity'

describe('documented backend API adapters', () => {
  beforeEach(() => {
    const values = new Map()
    vi.stubGlobal('localStorage', {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, String(value)),
      removeItem: key => values.delete(key),
      clear: () => values.clear(),
    })
    localStorage.clear()
    vi.restoreAllMocks()
  })

  afterEach(() => localStorage.clear())

  test('logs in with the documented Identity path and email field', async () => {
    vi.spyOn(api, 'post').mockResolvedValue({ data: { accessToken: 'access', refreshToken: 'refresh' } })

    await login({ identifier: 'learner@example.test', password: 'a-password' })

    expect(api.post).toHaveBeenCalledWith('/api/v1/auth/login', {
      email: 'learner@example.test',
      password: 'a-password',
    })
    expect(tokenStore.access).toBe('access')
    expect(tokenStore.refresh).toBe('refresh')
  })

  test('logs out through Identity and clears tokens even when the dependency fails', async () => {
    tokenStore.set('access', 'refresh')
    vi.spyOn(api, 'post').mockRejectedValue(new Error('identity unavailable'))

    await expect(logout()).resolves.toBe(false)

    expect(api.post).toHaveBeenCalledWith('/api/v1/auth/logout', { refreshToken: 'refresh' })
    expect(tokenStore.access).toBeNull()
    expect(tokenStore.refresh).toBeNull()
  })

  test('uses Profile /me with merge-patch media type and documented fields', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: { fullName: 'Learner', bio: 'Math' } })
    vi.spyOn(api, 'patch').mockResolvedValue({ data: { fullName: 'Updated', bio: null } })

    await expect(getMyProfile()).resolves.toEqual({ fullName: 'Learner', bio: 'Math' })
    await updateMyProfile({ fullName: 'Updated', bio: null })

    expect(api.get).toHaveBeenCalledWith('/api/v1/profiles/me')
    expect(api.patch).toHaveBeenCalledWith('/api/v1/profiles/me', { fullName: 'Updated', bio: null }, {
      headers: { 'Content-Type': 'application/merge-patch+json' },
    })
  })

  test('uses Identity users/me for authenticated identity and roles', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: { userId: 'identity-user', email: 'real@example.test', roles: ['LEARNER'] } })

    await expect(getCurrentIdentity()).resolves.toEqual({ userId: 'identity-user', email: 'real@example.test', roles: ['LEARNER'] })
    expect(api.get).toHaveBeenCalledWith('/api/v1/users/me')
  })

  test('uses Marketplace create and mine endpoints without inventing response data', async () => {
    tokenStore.set('access', 'refresh')
    vi.spyOn(api, 'post').mockResolvedValue({ data: { id: 'opportunity-id' } })
    vi.spyOn(api, 'get').mockResolvedValue({ data: [{ id: 'opportunity-id' }] })
    const request = {
      subjectId: '11111111-1111-4111-8111-111111111111',
      gradeId: '22222222-2222-4222-8222-222222222222',
      title: 'Math Tutor',
      description: 'Algebra help',
      teachingMode: 'ONLINE',
      district: 'Hai Chau',
      feeAmount: 150000,
      feeUnit: 'SESSION',
      feeNegotiable: false,
      timePreferences: [],
    }

    await expect(createOpportunity(request)).resolves.toEqual({ id: 'opportunity-id' })
    await expect(getMyOpportunities()).resolves.toEqual([{ id: 'opportunity-id' }])
    expect(api.post).toHaveBeenCalledWith('/api/v1/opportunities', request)
    expect(api.get).toHaveBeenCalledWith('/api/v1/opportunities/mine')
  })

  test('does not silently map unresolved frontend request semantics into Marketplace fields', async () => {
    tokenStore.set('access', 'access')

    await expect(createTutorRequestOpportunity({ teachingMode: 'HYBRID', rate: { min: 1, max: 2 } }))
      .rejects.toMatchObject({ code: 'BACKEND_CONTRACT_GAP' })
  })

  test('does not report unauthenticated API persistence without a server response', async () => {
    tokenStore.clear()
    const post = vi.spyOn(api, 'post')

    await expect(createOpportunity({ subjectId: 'id', gradeId: 'id' })).rejects.toMatchObject({ code: 'AUTH_REQUIRED' })
    expect(post).not.toHaveBeenCalled()
  })

  test('keeps the explicitly named demo opportunity path available without persistence claims', async () => {
    tokenStore.clear()
    const post = vi.spyOn(api, 'post')

    await expect(createTutorRequestOpportunity({ title: 'Demo opportunity' })).resolves.toEqual({
      title: 'Demo opportunity',
    })
    expect(post).not.toHaveBeenCalled()
  })
})
