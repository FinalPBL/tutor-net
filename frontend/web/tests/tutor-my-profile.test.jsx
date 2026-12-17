import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import * as accountMode from '@/features/account-mode/model/accountMode'
import * as profileEntity from '@/entities/profile'
import { getCurrentUser } from '@/entities/user'
import { TutorMyProfile } from '@/pages/my-profile/ui/TutorMyProfile'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

function render(profile, userOverrides = {}) {
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? `header.${btoa(JSON.stringify({ sub: '11111111-1111-4111-8111-111111111111' }))}.signature` : null, setItem() {}, removeItem() {} })
  const account = { mode: 'tutor', source: 'authenticated', applicationStatus: 'Approved', user: { ...getCurrentUser(), ...userOverrides } }
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue(account)
  vi.spyOn(profileEntity, 'useMyProfile').mockReturnValue({ profile, isSuccess: true, isPending: false, provisioning: false })
  return renderToStaticMarkup(<MemoryRouter><TutorMyProfile account={account} /></MemoryRouter>)
}

test('Tutor profile displays qualifications and teaching details saved by Profile', () => {
  const markup = render({
    fullName: 'Tutor One', location: { province: 'Da Nang', district: 'Hai Chau' }, bio: 'Patient teaching.',
    educations: [{ degree: 'Teaching degree' }],
    tutor: {
      experienceYears: 4, teachingMode: 'ONLINE', certificates: [{ certificateName: 'Teaching certificate' }],
      teachingAreas: [{ province: 'Da Nang', district: 'Hai Chau' }],
      rates: [{ amount: 200000, billingUnit: 'HOUR' }],
    },
  })
  for (const value of ['three-column-layout', 'Professional profile', 'Teaching capabilities', 'Teaching information', 'Teaching degree', '4 years', 'Teaching certificate', 'Hai Chau', 'Online', '200,000 VND / hour', 'Patient teaching.', 'Edit Profile']) expect(markup).toContain(value)
  expect(markup).not.toContain('Learner Profile')
  expect(markup).not.toContain('17:00')
})

test('missing qualifications remain empty and structured availability uses existing formatting', () => {
  const markup = render(null, { preferredTimes: [{ dayOfWeek: 'MONDAY', startTime: '17:00', endTime: '21:00' }] })
  expect(markup).toContain('Not added yet')
  expect(markup).toContain('Mon')
  expect(markup).toContain('17:00–21:00')
  expect(markup).not.toContain('Edit Profile')
  expect(markup).not.toContain('undefined')
  expect(markup).toContain('Skills are not available in the current profile.')
})

test('tutor profile editing stays hidden when a stale profile is supplied without an authenticated actor', () => {
  vi.stubGlobal('localStorage', { getItem: () => null, setItem() {}, removeItem() {} })
  const account = { mode: 'tutor', source: 'authenticated', applicationStatus: 'Approved', user: getCurrentUser() }
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue(account)
  vi.spyOn(profileEntity, 'useMyProfile').mockReturnValue({ profile: { fullName: 'Stale profile' } })
  const markup = renderToStaticMarkup(<MemoryRouter><TutorMyProfile account={account} /></MemoryRouter>)
  expect(markup).not.toContain('Edit Profile')
})
