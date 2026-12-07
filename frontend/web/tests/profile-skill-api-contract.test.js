import { afterEach, describe, expect, test, vi } from 'vitest'
import { api } from '@/shared/api'
import { getMyProfile, updateMyProfile } from '@/entities/profile/api/profileApi'
import { loadMarketplaceCatalog } from '@/features/create-tutor-request/api/skillCatalogApi'

const profile = { userId: 'learner-1', fullName: 'Learner', bio: 'Math' }

afterEach(() => vi.restoreAllMocks())

describe('Profile and Skill service contract paths', () => {
  test('reads and merge-patches the authenticated profile through the shared API client', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: profile })
    vi.spyOn(api, 'patch').mockResolvedValue({ data: { ...profile, bio: null } })

    await expect(getMyProfile()).resolves.toEqual(profile)
    await expect(updateMyProfile({ bio: null })).resolves.toEqual({ ...profile, bio: null })

    expect(api.get).toHaveBeenCalledWith('/api/v1/profiles/me', { signal: undefined })
    expect(api.patch).toHaveBeenCalledWith('/api/v1/profiles/me', { bio: null }, {
      headers: { 'Content-Type': 'application/merge-patch+json' },
      signal: undefined,
    })
  })

  test('loads subject and grade catalogs with the documented activeOnly filter', async () => {
    const subjects = [{ id: 'subject-1', name: 'Mathematics', status: 'ACTIVE' }]
    const grades = [{ id: 'grade-8', name: 'Grade 8', status: 'ACTIVE' }]
    vi.spyOn(api, 'get').mockImplementation(async path => ({ data: path.endsWith('/subjects') ? subjects : grades }))

    await expect(loadMarketplaceCatalog()).resolves.toEqual({ subjects, grades })

    expect(api.get).toHaveBeenNthCalledWith(1, '/api/v1/subjects', { params: { activeOnly: true } })
    expect(api.get).toHaveBeenNthCalledWith(2, '/api/v1/grades', { params: { activeOnly: true } })
  })

  test('rejects malformed catalog responses instead of fabricating options', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: { items: [] } })

    await expect(loadMarketplaceCatalog()).rejects.toThrow('Skill catalog returned an invalid response')
  })
})
