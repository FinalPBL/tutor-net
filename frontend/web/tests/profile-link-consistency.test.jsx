// View Profile is offered the same way wherever another person appears: always shown (the Profile
// page itself reports a 404, BE-034), and a load error is never shown as "not published".
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

// T-hidden: Profile answers 404. T-failed: Profile failed to load.
vi.mock('@/entities/profile', async () => ({
  ...(await vi.importActual('@/entities/profile')),
  usePublicPerson: id => ({ name: null, isPending: false, hidden: id === 'T-hidden', failed: id === 'T-failed', retry: () => {}, avatar: { src: null } }),
}))

import { MarketplaceRequestCard } from '@/widgets/opportunity-card/ui/MarketplaceRequestCard'
import { MyRequestCard } from '@/pages/my-requests/ui/MyRequestCard'
import { ROUTES } from '@/shared/config'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const render = element => renderToStaticMarkup(<MemoryRouter>{element}</MemoryRouter>)
const VIEW = { status: 'Open', subject: { label: 'Math' }, grade: { label: 'Grade 9' }, mode: 'Online', location: null, schedule: null, fee: null, created: 'Dec 3' }

test('Find Requests: each card links to the poster’s learner profile', () => {
  const markup = render(<MarketplaceRequestCard request={{ id: 'r1', title: 'Math tutor', learnerUserId: 'L9' }} view={VIEW} onOpen={() => {}} />)
  expect(markup).toContain(`href="${ROUTES.publicLearner('L9')}"`)
  expect(markup).toContain('View Learner Profile')
})

test('My Requests: the matched tutor keeps View Profile when the profile is not published', () => {
  const offers = { isPending: false, isError: false, isSuccess: true, data: [{ id: 'o1', status: 'ACCEPTED', tutorUserId: 'T-hidden' }] }
  const markup = render(<MyRequestCard request={{ id: 'r1', title: 'Math tutor', status: 'CLOSED' }} view={VIEW} offers={offers} onOpen={() => {}} />)
  expect(markup).toContain('Tutor · profile not published yet')
  expect(markup).toContain(`href="${ROUTES.publicTutor('T-hidden')}"`)
})

test('My Requests: a load error is not reported as an unpublished profile', () => {
  const offers = { isPending: false, isError: false, isSuccess: true, data: [{ id: 'o1', status: 'ACCEPTED', tutorUserId: 'T-failed' }] }
  const markup = render(<MyRequestCard request={{ id: 'r1', title: 'Math tutor', status: 'CLOSED' }} view={VIEW} offers={offers} onOpen={() => {}} />)
  expect(markup).toContain('Couldn’t load tutor profile')
  expect(markup).not.toContain('not published')
  expect(markup).toContain(`href="${ROUTES.publicTutor('T-failed')}"`)
})
