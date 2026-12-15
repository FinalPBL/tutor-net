import { afterEach, describe, expect, test, vi } from 'vitest'
import { api, tokenStore } from '@/shared/api'
import { getMyProfile, updateMyProfile } from '@/entities/profile/api/profileApi'
import { listSubjects, loadMarketplaceCatalog, SKILL_CATALOG_MAX_PAGES, SKILL_CATALOG_PAGE_LIMIT } from '@/features/create-tutor-request/api/skillCatalogApi'
import { getTutorCapability, saveTutorSkills, saveTutorTeachingPairs } from '@/features/tutor-profile-setup/api/tutorCapabilityApi'

const profile = { userId: 'learner-1', fullName: 'Learner', bio: 'Math' }

afterEach(() => vi.restoreAllMocks())

describe('Profile and Skill service contract paths', () => {
  test('uses the active tutor subject for the read and the separate owner writes', async () => {
    const id = '00000000-0000-4000-8000-000000000001'
    vi.spyOn(tokenStore, 'access', 'get').mockReturnValue(`header.${btoa(JSON.stringify({ sub: id }))}.signature`)
    const get = vi.spyOn(api, 'get').mockResolvedValue({ data: { tutorUserId: id } })
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { tutorUserId: id } })
    const pairs = [{ subjectId: 'subject', gradeId: 'grade' }]
    const config = { __expectedSessionEpoch: tokenStore.epoch }

    await getTutorCapability(id)
    await saveTutorTeachingPairs(id, pairs)
    await saveTutorSkills(id, ['skill'])
    expect(get).toHaveBeenCalledWith(`/api/v1/tutors/${id}/capability`, { ...config, signal: undefined })
    expect(put).toHaveBeenNthCalledWith(1, `/api/v1/tutors/${id}/teaching-pairs`, { teachingPairs: pairs }, config)
    expect(put).toHaveBeenNthCalledWith(2, `/api/v1/tutors/${id}/skills`, { skillIds: ['skill'] }, config)

    await expect(saveTutorSkills('different-tutor', [])).rejects.toThrow('The tutor session changed.')
    expect(put).toHaveBeenCalledTimes(2)
  })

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

    expect(api.get).toHaveBeenNthCalledWith(1, '/api/v1/subjects', { params: { activeOnly: true, page: 0, size: 20 }, signal: undefined })
    expect(api.get).toHaveBeenNthCalledWith(2, '/api/v1/grades', { params: { activeOnly: true, page: 0, size: 20 }, signal: undefined })
  })

  test('drains more than 20 subjects and grades in order without duplicate IDs', async () => {
    const subjectRows = Array.from({ length: 21 }, (_, index) => ({ id: `subject-${index}`, name: `Subject ${index}` }))
    const gradeRows = Array.from({ length: 23 }, (_, index) => ({ id: `grade-${index}`, name: `Grade ${index}` }))
    const get = vi.spyOn(api, 'get').mockImplementation(async (path, { params }) => {
      const source = path.endsWith('/subjects') ? subjectRows : gradeRows
      const start = params.page * params.size
      const pageItems = source.slice(start, start + params.size)
      if (params.page === 1 && pageItems.length) pageItems.unshift(source[start - 1])
      return { data: pageItems }
    })

    await expect(loadMarketplaceCatalog()).resolves.toEqual({ subjects: subjectRows, grades: gradeRows })
    for (const path of ['/api/v1/subjects', '/api/v1/grades']) {
      expect(get.mock.calls.filter(([calledPath]) => calledPath === path).map(([, { params }]) => params)).toEqual([
        { activeOnly: true, page: 0, size: 20 },
        { activeOnly: true, page: 1, size: 20 },
      ])
    }
  })

  test('stops when a legacy backend repeats the same full page without new IDs', async () => {
    const fullPage = Array.from({ length: 20 }, (_, index) => ({ id: `subject-${index}` }))
    const get = vi.spyOn(api, 'get').mockResolvedValue({ data: fullPage })

    await expect(listSubjects()).resolves.toEqual(fullPage)
    expect(get).toHaveBeenCalledTimes(2)
    expect(get.mock.calls.map(([, { params }]) => params.page)).toEqual([0, 1])
  })

  test('rejects at the page bound instead of returning a partial catalog', async () => {
    const get = vi.spyOn(api, 'get').mockImplementation(async (_path, { params }) => ({
      data: Array.from({ length: 20 }, (_, index) => ({ id: `subject-${params.page}-${index}` })),
    }))

    await expect(listSubjects()).rejects.toMatchObject({ code: SKILL_CATALOG_PAGE_LIMIT })
    expect(get).toHaveBeenCalledTimes(SKILL_CATALOG_MAX_PAGES)
    expect(get.mock.calls.at(-1)[1].params).toEqual({ activeOnly: true, page: SKILL_CATALOG_MAX_PAGES - 1, size: 20 })
  })

  test('rejects malformed catalog responses instead of fabricating options', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: { items: [] } })

    await expect(loadMarketplaceCatalog()).rejects.toThrow('Skill catalog returned an invalid response')
  })
})
