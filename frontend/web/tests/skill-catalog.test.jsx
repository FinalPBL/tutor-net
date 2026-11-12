import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { api, tokenStore } from '@/shared/api/client'
import { getActiveGrades, getActiveSubjects } from '@/entities/skill/api/skillApi'
import { getCatalogOptions, isCatalogSelectionValid, retryCatalogQueries } from '@/features/create-tutor-request/model/catalog'
import { validateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { createTutorRequest } from '@/features/create-tutor-request/model/createTutorRequest'

vi.mock('@tanstack/react-query', () => ({ useQuery: vi.fn() }))
import { useQuery } from '@tanstack/react-query'
import { CreateTutorRequestModal } from '@/features/create-tutor-request/ui/CreateTutorRequestModal'

const activeSubject = { id: '11111111-1111-4111-8111-111111111111', code: 'MATH', name: 'Mathematics', status: 'ACTIVE' }
const inactiveSubject = { id: '22222222-2222-4222-8222-222222222222', code: 'OLD', name: 'Old Subject', status: 'INACTIVE' }
const activeGrade = { id: '33333333-3333-4333-8333-333333333333', code: 'G8', name: 'Grade 8', status: 'ACTIVE' }
const demoUser = { id: 'demo', name: 'Learner', initials: 'L', roles: ['learner'] }
const validValues = { subjectId: activeSubject.id, gradeId: activeGrade.id, teachingMode: 'ONLINE', area: 'Hai Chau', budgetMin: '1', budgetMax: '2', days: ['MONDAY'], times: ['Morning'], description: '' }

function renderModal(user = demoUser) {
  return renderToStaticMarkup(React.createElement(MemoryRouter, null,
    React.createElement(CreateTutorRequestModal, { user, onClose: vi.fn(), onSuccess: vi.fn() })))
}

beforeEach(() => {
  vi.stubGlobal('React', React)
  const values = new Map()
  vi.stubGlobal('localStorage', {
    getItem: key => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, String(value)),
    removeItem: key => values.delete(key),
    clear: () => values.clear(),
  })
  vi.restoreAllMocks()
})

afterEach(() => vi.unstubAllGlobals())

describe('Skill catalog adapters', () => {
  test('fetches active Subjects through the Gateway path and preserves UUIDs', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [activeSubject, inactiveSubject] })

    await expect(getActiveSubjects()).resolves.toEqual([activeSubject])
    expect(api.get).toHaveBeenCalledWith('/api/v1/subjects', { params: { activeOnly: true } })
    expect(getCatalogOptions([activeSubject])).toEqual([{ id: activeSubject.id, name: activeSubject.name, status: 'ACTIVE' }])
  })

  test('fetches active Grades through the Gateway path and preserves UUIDs', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [activeGrade] })

    await expect(getActiveGrades()).resolves.toEqual([activeGrade])
    expect(api.get).toHaveBeenCalledWith('/api/v1/grades', { params: { activeOnly: true } })
    expect(isCatalogSelectionValid(activeGrade.id, [activeGrade])).toBe(true)
  })

  test('rejects inactive catalog selections at the validation boundary', () => {
    const inactive = { id: 'inactive-id', name: 'Retired', status: 'INACTIVE' }

    expect(isCatalogSelectionValid(inactive.id, [inactive])).toBe(false)
    expect(validateTutorRequest({ subjectId: inactive.id, gradeId: activeGrade.id, teachingMode: 'ONLINE', area: 'Hai Chau', budgetMin: '1', budgetMax: '2', days: ['MONDAY'], times: ['Morning'], description: '' }, {
      subjects: [inactive],
      grades: [activeGrade],
    })).toMatchObject({ subjectId: 'Choose a subject.' })

    expect(validateTutorRequest({ subjectId: activeSubject.id, gradeId: inactive.id, teachingMode: 'ONLINE', area: 'Hai Chau', budgetMin: '1', budgetMax: '2', days: ['MONDAY'], times: ['Morning'], description: '' }, {
      subjects: [activeSubject],
      grades: [inactive],
    })).toMatchObject({ gradeId: 'Choose a grade.' })
  })

  test('requires exact ACTIVE status for authenticated selections, including stale or injected entries', () => {
    const missingStatus = { id: 'missing-status', name: 'Injected' }
    const inactive = { id: 'inactive-id', name: 'Retired', status: 'INACTIVE' }

    expect(validateTutorRequest({ ...validValues, subjectId: activeSubject.id }, {
      subjects: [activeSubject],
      grades: [activeGrade],
      requireActiveCatalog: true,
    })).toEqual({})
    expect(validateTutorRequest({ ...validValues, subjectId: missingStatus.id }, {
      subjects: [missingStatus],
      grades: [activeGrade],
      requireActiveCatalog: true,
    })).toMatchObject({ subjectId: 'Choose a subject.' })
    expect(validateTutorRequest({ ...validValues, gradeId: inactive.id }, {
      subjects: [activeSubject],
      grades: [inactive],
      requireActiveCatalog: true,
    })).toMatchObject({ gradeId: 'Choose a grade.' })
  })

  test('keeps status-less static catalogs valid for explicit demo mode', () => {
    expect(validateTutorRequest({ ...validValues, subjectId: 'Math', gradeId: 'Grade 8' }, {
      subjects: [{ id: 'Math', name: 'Math' }],
      grades: [{ id: 'Grade 8', name: 'Grade 8' }],
    })).toEqual({})
  })

  test('enforces ACTIVE status again in the final authenticated request-model validation', async () => {
    const user = { id: 'learner', name: 'Learner', initials: 'L', roles: ['learner'] }
    await expect(createTutorRequest(user, validValues, {
      subjects: [{ id: activeSubject.id, name: activeSubject.name }],
      grades: [activeGrade],
      requireActiveCatalog: true,
      checkQuota: vi.fn(),
      save: vi.fn(),
    })).rejects.toThrow('Please complete the required request fields.')
  })

  test.each([401, 403, 404, 503])('propagates Gateway %s without demo fallback', async status => {
    vi.spyOn(api, 'get').mockRejectedValue({ response: { status } })

    await expect(getActiveSubjects()).rejects.toMatchObject({ response: { status } })
  })
})

describe('Create tutor request catalog states', () => {
  test('authenticated modal renders API catalog names and UUID option values', () => {
    tokenStore.set('access', 'access')
    useQuery.mockImplementation(({ queryKey }) => ({
      data: queryKey[1] === 'subjects' ? [activeSubject] : [activeGrade],
      isLoading: false,
      isError: false,
      refetch: vi.fn(),
    }))

    const markup = renderModal()

    expect(markup).toContain('Mathematics')
    expect(markup).toContain(`value="${activeSubject.id}"`)
    expect(markup).toContain('Grade 8')
    expect(markup).toContain(`value="${activeGrade.id}"`)
    expect(markup).not.toContain('Math</option>')
  })

  test('demo modal continues to render static demo catalogs', () => {
    useQuery.mockImplementation(() => ({ data: undefined, isLoading: false, isError: false, refetch: vi.fn() }))

    const markup = renderModal()

    expect(markup).toContain('Math')
    expect(markup).toContain('Grade 8')
  })

  test('catalog failure disables authenticated submission and exposes retry', () => {
    tokenStore.set('access', 'access')
    const refetch = vi.fn()
    useQuery.mockImplementation(() => ({ data: undefined, isLoading: false, isError: true, error: new Error('catalog unavailable'), refetch }))

    const markup = renderModal()

    expect(markup).toContain('Could not load subjects or grades')
    expect(markup).toContain('Retry')
    expect(markup).toContain('disabled=""')
  })

  test('retry refetches both catalogs', async () => {
    const subjectRefetch = vi.fn().mockResolvedValue(undefined)
    const gradeRefetch = vi.fn().mockResolvedValue(undefined)

    await retryCatalogQueries({ refetch: subjectRefetch }, { refetch: gradeRefetch })

    expect(subjectRefetch).toHaveBeenCalledOnce()
    expect(gradeRefetch).toHaveBeenCalledOnce()
  })

  test('surfaces retry rejection to the caller without creating an unhandled rejection', async () => {
    const failure = new Error('catalog still unavailable')

    await expect(retryCatalogQueries({ refetch: vi.fn().mockRejectedValue(failure) }, { refetch: vi.fn().mockResolvedValue(undefined) }))
      .rejects.toBe(failure)
  })
})
