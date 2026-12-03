import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter, Routes, Route } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'

// Tutor My Profile renders the Profile Service response (GET /profiles/me, tutor section); no local
// draft is read. Network hooks are replaced at the entity boundary.
const state = vi.hoisted(() => ({ profile: null }))
vi.mock('@/entities/profile', async () => {
  const actual = await vi.importActual('@/entities/profile')
  return {
    ...actual,
    usePublicTutor: () => ({ data: state.profile, isPending: false, isError: false }),
    usePublicLearner: () => ({ data: state.profile, isPending: false, isError: false }),
    useMyProfile: () => ({ profile: state.profile, userId: 'tutor-1', isPending: !state.profile, isError: false }),
    useCurrentAccount: () => ({ data: { userId: 'tutor-1', email: 'tutor@example.test' }, isPending: false }),
    useAvatarImage: () => ({ src: null, onError() {}, onLoad() {} }),
    useEducations: () => ({ data: [], isSuccess: true, isPending: false, isError: false }),
  }
})
vi.mock('@/features/account-mode/model/accountMode', () => ({ useAccountMode: () => ({ mode: 'tutor', user: { roles: ['TUTOR'] } }) }))

import { PublicTutorProfilePage } from '@/pages/public-tutor-profile/ui/PublicTutorProfilePage'
import { PublicLearnerProfilePage } from '@/pages/public-learner-profile/ui/PublicLearnerProfilePage'
import { ConfirmDialog } from '@/shared/ui'
import { ProfileHero, ProfileRoleBadges } from '@/widgets/profile-page'
import { TutorMyProfile } from '@/pages/my-profile/ui/TutorMyProfile'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { vi.unstubAllGlobals() })

const account = { mode: 'tutor', source: 'authenticated', user: { name: 'Account', initials: 'AC', roles: ['TUTOR'] } }
function render(profile, profileAction) {
  state.profile = profile
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false, retry: false } } })
  return renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter initialEntries={[{ pathname: "/me", state: { profileAction } }]}><TutorMyProfile account={account} /></MemoryRouter></QueryClientProvider>)
}

const PROFILE = {
  userId: 'tutor-1', fullName: 'Tutor One', bio: 'Patient teaching.', avatarUrl: null,
  location: { id: 'l-1', province: 'Da Nang', district: 'Hai Chau' }, educations: [],
  tutor: {
    experienceYears: 4, teachingMode: 'BOTH', verificationStatus: 'PENDING', visibility: 'PUBLIC', missingFields: [],
    experiences: [{ id: 'e-1', title: 'Math tutor', organization: 'Center A', startDate: '2022-01-01', endDate: null, description: null }],
    certificates: [{ id: 'c-1', certificateName: 'IELTS 8.0', issuer: 'British Council', verificationStatus: 'VERIFIED', fileUrl: '/api/v1/tutors/tutor-1/certificates/c-1/file' }],
    rates: [{ id: 'r-1', billingUnit: 'HOUR', amount: 200000 }],
    teachingAreas: [{ id: 'l-1', province: 'Da Nang', district: 'Hai Chau' }], currency: 'VND',
  },
}

test('Tutor profile shows the Profile Service tutor section and editing actions', () => {
  const markup = render(PROFILE)
  for (const value of ['profile-page-container', 'Personal information', 'Tutor One', 'tutor@example.test', 'Patient teaching.', 'Teaching information', '4 years', 'Hybrid', 'Hai Chau, Da Nang',
    'Teaching capabilities', 'Teaching rates', '200,000 VND / hour', 'Experience', 'Math tutor', 'Center A', 'Jan 2022 – Present', 'Certificates', 'IELTS 8.0', 'British Council', 'Verified',
    'Verification pending', 'Visible to learners', 'Edit Profile', 'Add experience', 'Add certificate', 'View public profile', 'aria-label="Account options"']) expect(markup).toContain(value)
  expect(markup).not.toContain('aria-label="Profile side panel"')
  expect(markup).not.toContain('My learners')
  expect(markup).not.toContain('<h2 class="text-base font-semibold text-stone-900">Account &amp; Security')
  const heroEnd = markup.indexOf('</section>')
  expect(markup.indexOf('Verification and public visibility')).toBeLessThan(heroEnd)
  expect(markup.indexOf('Visible to learners')).toBeLessThan(heroEnd)
  // Only a REJECTED profile can be sent for review again; BE-013 fields are not offered.
  expect(markup).not.toContain('Request verification again')
  for (const value of ['Tutor Availability', 'Achievements', 'Learner Profile', 'undefined']) expect(markup).not.toContain(value)
})

test('without a tutor extension only the creation form is offered', () => {
  const markup = render({ ...PROFILE, tutor: null })
  expect(markup).toContain('Create tutor profile')
  expect(markup).toContain('Create your tutor profile first.')
  expect(markup).toContain('Create your tutor profile to start verification.')
  expect(markup).not.toContain('Add experience')
  expect(markup).not.toContain('View public profile')
})

test('a rejected profile offers a new verification request', () => {
  const markup = render({ ...PROFILE, tutor: { ...PROFILE.tutor, verificationStatus: 'REJECTED', visibility: 'HIDDEN', missingFields: ['fullName'] } })
  expect(markup).toContain('Verification rejected')
  expect(markup).toContain('Request verification again')
  expect(markup).toContain('To show it, add: full name.')
})

// The public pages share the section presentation but never receive owner CRUD controls or
// certificate signed-file actions, even when the returned profile contains those records.
test.each(['VERIFIED', 'PENDING', 'REJECTED', 'UNKNOWN'])('public tutor preserves %s status and excludes personal management actions', status => {
  state.profile = { ...PROFILE, tutor: { ...PROFILE.tutor, verificationStatus: status,
    certificates: [{ ...PROFILE.tutor.certificates[0], verificationStatus: status }] } }
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false, retry: false } } })
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter initialEntries={['/tutors/00000000-0000-4000-8000-000000000001']}><Routes><Route path="/tutors/:userId" element={<PublicTutorProfilePage />} /></Routes></MemoryRouter></QueryClientProvider>)
  for (const text of ['Teaching rates', '200,000 VND / hour', 'Math tutor', 'IELTS 8.0']) expect(markup).toContain(text)
  for (const text of ['Add experience', 'Edit certificate', 'Delete certificate', 'View file', 'Account settings', 'tutor@example.test']) expect(markup).not.toContain(text)
  const color = { VERIFIED: 'text-green-800', PENDING: 'text-amber-800', REJECTED: 'text-red-800', UNKNOWN: 'text-stone-700' }[status]
  expect(markup).toContain(color)
  expect(markup).toContain({ VERIFIED: 'Verified', PENDING: 'Pending review', REJECTED: 'Rejected', UNKNOWN: 'Status unavailable' }[status])
})

test('public learner education remains read-only', () => {
  state.profile = { ...PROFILE, educations: [{ id: 'ed-1', institutionName: 'Public school', degree: 'BSc', fieldOfStudy: 'Math' }] }
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false, retry: false } } })
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter initialEntries={['/learners/00000000-0000-4000-8000-000000000001']}><Routes><Route path="/learners/:userId" element={<PublicLearnerProfilePage />} /></Routes></MemoryRouter></QueryClientProvider>)
  expect(markup).toContain('Public school')
  expect(markup).toContain('BSc · Math')
  for (const text of ['Add education', 'Edit education', 'Delete education', 'Account settings']) expect(markup).not.toContain(text)
})

test('FIX-20 hero and role badges survive UI-06 integration', () => {
  const markup = renderToStaticMarkup(<ProfileHero avatar={<span>Photo</span>} name="Profile name" badges={<ProfileRoleBadges roles={['LEARNER', 'TUTOR']} />} />)
  for (const text of ['bg-gradient-to-r', 'basis-48', 'Profile name', '>Learner</span>', '>Tutor</span>']) expect(markup).toContain(text)
})

test('non-profile confirmation keeps its original button geometry', () => {
  const markup = renderToStaticMarkup(<ConfirmDialog open={false} title="Confirm" onCancel={() => {}} onConfirm={() => {}} />)
  expect(markup.match(/min-h-11 px-4/g)).toHaveLength(2)
})

test('Tutor Workspace actions open the existing editor and account settings', () => {
  expect(render(PROFILE, 'edit')).toContain('id="profile-name"')
  expect(render(PROFILE, 'settings')).toContain('Sign-in methods')
})
