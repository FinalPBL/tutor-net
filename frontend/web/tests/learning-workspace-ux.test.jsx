// FIX-14 — My Learning / My Teaching: one card per person, matched requests (never lessons), the
// newest three shown first with "View All", full names, no Connections card, correct sidebar state.
import React from 'react'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'

const state = { relationships: [] }
vi.mock('@/entities/opportunity/model/marketplaceQueries', async () => ({
  ...(await vi.importActual('@/entities/opportunity/model/marketplaceQueries')),
  useMyRelationships: () => ({ data: state.relationships, isPending: false, isError: false, isSuccess: true }),
}))
vi.mock('@/entities/profile', async () => ({
  ...(await vi.importActual('@/entities/profile')),
  useSessionUserId: () => 'me',
  usePublicPerson: id => ({ name: id === 'T1' ? 'Nguyễn Thị Phương Thảo Hoàng Minh Anh' : `Person ${id}`, isPending: false, hidden: false, avatar: { src: null } }),
}))

import { LearningWorkspacePage } from '@/pages/learning-workspace'
import { ROUTES } from '@/shared/config'

const LEARNER_JWT = `e30.${btoa(JSON.stringify({ sub: 'me', roles: ['LEARNER', 'TUTOR'] })).replace(/=+$/, '')}.sig`
const rel = (id, learnerUserId, tutorUserId, day) => ({ id, learnerUserId, tutorUserId, acceptedOfferId: `o-${id}`, createdAt: `2026-12-0${day}T10:00:00Z` })
// Learner side: T1 matched on five requests, T2 on one. Tutor side: L1 on one.
const RELATIONSHIPS = [1, 2, 3, 4, 5].map(day => rel(`t1-${day}`, 'me', 'T1', day)).concat([rel('t2', 'me', 'T2', 6), rel('l1', 'L1', 'me', 7)])

let storage
beforeEach(() => {
  vi.stubGlobal('React', React)
  storage = new Map([['access_token', LEARNER_JWT]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
  state.relationships = RELATIONSHIPS
})
afterEach(() => vi.unstubAllGlobals())

const render = (role, entry) => renderToStaticMarkup(
  <QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={[entry]}><LearningWorkspacePage role={role} /></MemoryRouter></QueryClientProvider>,
)
const count = (markup, pattern) => (markup.match(pattern) ?? []).length

describe('My Learning', () => {
  test('one card per tutor, counted as matched requests, with the new labels', () => {
    const markup = render('learner', ROUTES.myLearning)
    expect(count(markup, /data-person-id="/g)).toBe(2)
    expect(markup).toContain('5 matched requests')
    expect(markup).toContain('1 matched request<')
    expect(markup).toContain('View Matched Requests')
    expect(markup).toContain('Matched Requests</dt>')
    expect(markup).not.toMatch(/View details|>Matches<| matches</)
    expect(markup).not.toMatch(/session|lesson/i)
  })

  test('the full name is shown without early truncation', () => {
    const markup = render('learner', ROUTES.myLearning)
    expect(markup).toContain('Nguyễn Thị Phương Thảo Hoàng Minh Anh')
    expect(markup).not.toMatch(/class="truncate[^"]*text-base/)
  })

  test('an opened card shows the three newest matched requests and View All for the rest', () => {
    const markup = render('learner', `${ROUTES.myLearning}#person-T1`)
    const ids = [...markup.matchAll(/data-relationship-id="([^"]+)"/g)].map(match => match[1])
    expect(ids).toEqual(['t1-5', 't1-4', 't1-3'])
    expect(markup).toContain('View All (2 more)')
    expect(markup).toContain('aria-label="Matched Requests"')
  })

  test('no Connections card, and the sidebar does not mark My Requests as the current page', () => {
    const markup = render('learner', ROUTES.myLearning)
    expect(markup).not.toContain('Connections')
    expect(markup).not.toMatch(new RegExp(`href="${ROUTES.myRequests}"[^>]*aria-current="page"`))
  })
})

describe('My Teaching', () => {
  test('shows only tutor-side matches (FIX-13) with the new labels', () => {
    const markup = render('tutor', `${ROUTES.myTeaching}#person-L1`)
    expect(count(markup, /data-person-id="/g)).toBe(1)
    expect(markup).toContain('data-person-id="L1"')
    expect(markup).toContain('1 matched request<')
    expect(markup).toContain('Hide Matched Requests')
    expect(markup).not.toContain('View All')
    expect(markup).not.toContain('Connections')
  })
})
