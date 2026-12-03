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
  // T2: Profile answers 404 (not published). L1: Profile failed to load (500).
  usePublicPerson: id => ({
    name: id === 'T1' ? 'Nguyễn Thị Phương Thảo Hoàng Minh Anh' : ['T2', 'L1'].includes(id) ? null : `Person ${id}`,
    isPending: false, hidden: id === 'T2', failed: id === 'L1', retry: () => {}, avatar: { src: null },
  }),
}))

import { MatchedPerson } from '@/pages/learning-workspace/ui/MatchedPerson'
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
    const markup = render('learner', `${ROUTES.myLearning}?view=people`)
    expect(count(markup, /data-person-id="/g)).toBe(2)
    expect(markup).toContain('5 matched requests')
    expect(markup).toContain('1 matched request<')
    expect(markup).toContain('View Matched Requests')
    expect(markup).toMatch(/Matched Requests<\/dt>/)
    expect(markup).not.toMatch(/View details|>Matches<| matches</)
    expect(markup).not.toMatch(/session|lesson/i)
  })

  test('the full name is shown without early truncation', () => {
    const markup = render('learner', `${ROUTES.myLearning}?view=people`)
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
    const markup = render('learner', `${ROUTES.myLearning}?view=people`)
    expect(markup).not.toContain('Connections')
    expect(markup).not.toMatch(new RegExp(`href="${ROUTES.myRequests}"[^>]*aria-current="page"`))
  })
})

describe('View Profile and card layout', () => {
  const card = (markup, id) => markup.slice(markup.indexOf(`data-person-id="${id}"`), markup.indexOf('</article>', markup.indexOf(`data-person-id="${id}"`)))
  test('View Profile is offered for every partner, also when Profile does not publish the profile', () => {
    const markup = render('learner', `${ROUTES.myLearning}?view=people`)
    expect(card(markup, 'T1')).toContain(`href="${ROUTES.publicTutor('T1')}"`)
    expect(card(markup, 'T2')).toContain(`href="${ROUTES.publicTutor('T2')}"`)
    expect(card(markup, 'T2')).toContain('Tutor · profile unavailable')
  })
  test('a load error is not shown as a non-public profile and can be retried', () => {
    const markup = card(render('tutor', `${ROUTES.myTeaching}?view=people`), 'L1')
    expect(markup).toContain('Couldn’t load learner profile')
    expect(markup).toContain('Try again')
    expect(markup).not.toContain('unavailable')
    expect(markup).toContain(`href="${ROUTES.publicLearner('L1')}"`)
  })
  test('actions sit on their own row below the person details', () => {
    const markup = card(render('learner', `${ROUTES.myLearning}?view=people`), 'T1')
    const details = markup.indexOf('matched request')
    expect(details).toBeGreaterThan(0)
    expect(markup.indexOf('View Profile')).toBeGreaterThan(details)
    expect(markup.indexOf('View Matched Requests')).toBeGreaterThan(details)
    expect(markup).not.toContain('shrink-0 flex-wrap gap-2')
  })
})

describe('Overview and card border', () => {
  test('one Overview component titled by role, with two stat tiles and the latest match', () => {
    const learning = render('learner', `${ROUTES.myLearning}?view=people`)
    expect(learning).toContain('Learning Overview')
    expect(learning).toMatch(/Tutors<\/dt><dd[^>]*>2<\/dd>/)
    expect(learning).toMatch(/Matched Requests<\/dt><dd[^>]*>6<\/dd>/)
    expect(learning).toContain('Latest match')
    expect(render('tutor', `${ROUTES.myTeaching}?view=people`)).toContain('Teaching Overview')
  })
  test('a card opened from a link keeps the plain 1px border (no ring)', () => {
    const markup = render('learner', `${ROUTES.myLearning}#person-T1`)
    expect(markup).toContain('data-relationship-id="t1-5"')
    expect(markup).not.toMatch(/ring-\d|ring-primary/)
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

describe('By request (FIX-19 default)', () => {
  test('one card per matched request with View Request, View Profile and the view switch', () => {
    const markup = render('learner', ROUTES.myLearning)
    expect(markup).toContain('role="tablist"')
    expect(markup).toContain('By Request (')
    expect((markup.match(/data-relationship-id=/g) ?? []).length).toBeGreaterThan(0)
    expect(markup).toContain('data-profile-link="tutor"')
  })
})


test('default request view links its selected tab to a panel and does not repeat role fallbacks', () => {
  const markup = render('tutor', ROUTES.myTeaching)
  expect(markup).toMatch(/role="tab"[^>]*aria-controls="[^"]+"[^>]*tabindex="0"[^>]*aria-selected="true"/)
  expect(markup).toContain('role="tabpanel"')
  expect(markup).toContain('By Learner (')
  expect(markup).not.toContain('Learner Learner')
  expect(markup).not.toContain('Learner</span>Learner · profile unavailable')
  expect(markup).toContain('Couldn’t load learner profile')
})

test('an unavailable learner is labelled exactly once in the shared counterpart row', () => {
  const markup = renderToStaticMarkup(<MatchedPerson person={{ name: null, hidden: true, isPending: false, failed: false, avatar: {} }} userId="hidden-learner" label="Learner" />)
  expect(markup).toContain('Learner · profile unavailable')
  expect((markup.match(/Learner/g) ?? []).length).toBe(1)
})
