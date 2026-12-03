import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ApplicationOverview } from '@/widgets/profile-sidebar/ui/ApplicationOverview'
import { Workspace } from '@/widgets/profile-sidebar/ui/Workspace'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { getApplicationSummary } from '@/entities/opportunity'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const render = node => renderToStaticMarkup(<MemoryRouter initialEntries={['/my-applications']}>{node}</MemoryRouter>)

test('application KPI grid retains real totals and the existing acceptance denominator', () => {
  const applications = ['PENDING', 'ACCEPTED', 'REJECTED', 'ACCEPTED', 'PENDING'].map((status, id) => ({ id, status }))
  const summary = getApplicationSummary(applications)
  const markup = render(<ApplicationOverview applications={applications} />)
  for (const label of ['Total', 'Pending', 'Accepted', 'Closed']) expect(markup).toContain(label)
  expect(markup).toContain('grid-cols-2')
  expect(markup).toContain(`${Math.round(summary.acceptedShare * 100)}% of your offers were accepted`)
  expect(markup).toContain('>5</dd>')
})

test('Workspace uses real personal routes and leaves page navigation to the Navbar', () => {
  const learner = render(<Workspace learner editable />)
  expect(learner).toContain('href="/learn/create-request"')
  expect(learner).toContain('Create Request')
  const tutor = render(<Workspace editable />)
  expect(tutor).toContain('View My Profile')
  expect(tutor).not.toContain('Create Request')
  for (const markup of [learner, tutor]) {
    for (const label of ['Edit Profile', 'Account Settings', 'Workspace']) expect(markup).toContain(label)
    for (const label of ['Find Requests', 'My Applications', 'My Teaching', 'My Network', 'My Requests', 'My Learning', 'Saved Posts']) expect(markup).not.toContain(label)
    expect((markup.match(/<section/g) ?? []).length).toBe(1)
    expect(markup).toContain('hover:bg-stone-50')
    expect(markup).toContain('focus-visible:outline-primary')
    expect((markup.match(/<svg/g) ?? []).length).toBe((markup.match(/<a /g) ?? []).length * 2)
    expect(markup).not.toContain('bg-primary text-white')
  }
  expect(render(<Workspace />)).not.toContain('Edit Profile')
})

test('application counts stay absent before data loads; real empty data can show zero', () => {
  const unknown = render(<ApplicationsSummaryCard />)
  expect(unknown).not.toContain('>0</span>')
  expect(render(<ApplicationsSummaryCard applications={[]} />)).toContain('>0</span>')
})
