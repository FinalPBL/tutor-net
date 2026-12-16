// @vitest-environment happy-dom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'

vi.mock('@/features/opportunity-search/api/searchApi', () => ({ searchOpportunities: vi.fn() }))
vi.mock('@/entities/skill/api/catalogApi', () => ({ listSubjects: vi.fn(), listGrades: vi.fn() }))

import { searchOpportunities } from '@/features/opportunity-search/api/searchApi'
import { listGrades, listSubjects } from '@/entities/skill/api/catalogApi'
import { useRemoteOpportunitySearch } from '@/features/opportunity-search/model/useRemoteOpportunitySearch'

const UUID_A = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'
const UUID_B = '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f'
const emptyFilters = subjectId => ({ subjects: [subjectId], grade: [], teachingModes: [] })

beforeEach(() => vi.clearAllMocks())
afterEach(() => { cleanup(); vi.restoreAllMocks() })

function deferred() {
  let resolve
  const promise = new Promise(resolvePromise => { resolve = resolvePromise })
  return { promise, resolve }
}

test('keeps loading, renders a successful empty page, and ignores an older filter response', async () => {
  const older = deferred()
  const newer = deferred()
  searchOpportunities.mockReturnValueOnce(older.promise).mockReturnValueOnce(newer.promise)
  const { result, rerender } = renderHook(({ filters }) => useRemoteOpportunitySearch(filters, '', 0, 5), {
    initialProps: { filters: emptyFilters(UUID_A) },
  })

  expect(result.current.status).toBe('loading')
  await waitFor(() => expect(searchOpportunities).toHaveBeenCalledTimes(1))
  rerender({ filters: emptyFilters(UUID_B) })
  await waitFor(() => expect(searchOpportunities).toHaveBeenCalledTimes(2))

  await act(async () => newer.resolve({ items: [], page: 0, size: 5, hasNext: false }))
  await waitFor(() => expect(result.current.status).toBe('ready'))
  expect(result.current.items).toEqual([])
  expect(result.current.hasNext).toBe(false)

  await act(async () => older.resolve({ items: [{ id: 'stale-result' }], page: 0, size: 5, hasNext: false }))
  expect(result.current.items).toEqual([])
})

test('keeps API failures in the error state without a mock result fallback', async () => {
  searchOpportunities.mockRejectedValueOnce(new Error('Search unavailable'))
  const filters = { subjects: [], grade: [], teachingModes: [] }
  const { result } = renderHook(() => useRemoteOpportunitySearch(filters, '', 0, 5))

  await waitFor(() => expect(result.current.status).toBe('error'))
  expect(result.current.items).toEqual([])
  expect(result.current.hasNext).toBe(false)
})

test('resolves selected UI subject and grade slugs through Skill catalog before Search', async () => {
  listSubjects.mockResolvedValueOnce([{ id: UUID_A, code: 'MATH', name: 'Mathematics' }])
  listGrades.mockResolvedValueOnce([{ id: UUID_B, code: 'GRADE_8', name: 'Grade 8' }])
  searchOpportunities.mockResolvedValueOnce({ items: [], page: 0, size: 5, hasNext: false })
  const filters = { subjects: ['math'], grade: ['8'], teachingModes: [] }
  const { result } = renderHook(() => useRemoteOpportunitySearch(filters, '', 0, 5))

  await waitFor(() => expect(result.current.status).toBe('ready'))
  expect(listSubjects).toHaveBeenCalledOnce()
  expect(listGrades).toHaveBeenCalledOnce()
  expect(searchOpportunities.mock.calls[0][0]).toEqual({ subjectId: [UUID_A], gradeId: [UUID_B], page: 0, size: 5 })
})

test('reuses the resolved structured filters when loading the next page', async () => {
  searchOpportunities
    .mockResolvedValueOnce({ items: [{ id: 'request-1' }], page: 0, size: 5, hasNext: true })
    .mockResolvedValueOnce({ items: [{ id: 'request-2' }], page: 1, size: 5, hasNext: false })
  const filters = { subjects: [UUID_A], grade: [], teachingModes: ['ONLINE'] }
  const { result } = renderHook(() => useRemoteOpportunitySearch(filters, '', 0, 5))

  await waitFor(() => expect(result.current.status).toBe('ready'))
  act(() => result.current.loadMore())
  await waitFor(() => expect(searchOpportunities).toHaveBeenCalledTimes(2))
  expect(searchOpportunities.mock.calls[1][0]).toEqual({ subjectId: [UUID_A], mode: 'ONLINE', page: 1, size: 5 })
  await waitFor(() => expect(result.current.items.map(item => item.id)).toEqual(['request-1', 'request-2']))
  expect(result.current.hasNext).toBe(false)
})
