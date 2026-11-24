import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import * as accountMode from '@/features/account-mode/model/accountMode'
import { getCurrentUser } from '@/entities/user'
import { TutorMyProfile } from '@/pages/my-profile/ui/TutorMyProfile'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

function render(preview) {
  const account = { mode: 'tutor', source: 'authenticated', applicationStatus: 'Approved', user: getCurrentUser() }
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue(account)
  return renderToStaticMarkup(<MemoryRouter><TutorMyProfile account={account} preview={preview} /></MemoryRouter>)
}

test('Tutor profile displays saved qualifications, teaching details and availability', () => {
  const markup = render({ status: 'EMAIL_VERIFIED', personalProfile: { fullName: 'Tutor One', phone: '0901234567', location: 'Hai Chau', bio: 'Patient teaching.' }, tutorDraft: {
    education: 'Teaching degree', experienceYears: '4', certifications: 'Teaching certificate', achievements: 'Teaching award',
    subjects: ['math'], grades: ['6'], teachingAreas: ['hai-chau'], teachingMode: 'ONLINE', availability: 'Monday 18:00–20:00', hourlyRate: '200000',
  } })
  for (const value of ['three-column-layout', 'Personal information', 'Professional profile', 'Teaching capabilities', 'Teaching information', 'Tutor Availability', 'Teaching degree', '4 years', 'Teaching certificate', 'Teaching award', 'Math', 'Grade 6', 'Hải Châu', 'Online', 'Monday 18:00–20:00', '200,000 VND / hour', 'Patient teaching.', 'Change Password', 'Account settings']) expect(markup).toContain(value)
  expect(markup).not.toContain('Learner Profile')
  // Tutor editing needs an Identity TUTOR role + Profile Service; the former demo-tutor editing is removed.
  expect(markup).not.toContain('Edit Profile')
})

test('missing qualifications remain empty and structured availability uses existing formatting', () => {
  const markup = render(null)
  expect(markup).toContain('Not added yet')
  expect(markup).toContain('Mon')
  expect(markup).toContain('17:00–21:00')
  expect(markup).not.toContain('Edit Profile')
  expect(markup).not.toContain('undefined')
  expect(markup).toContain('Skills are not available in the current profile.')
})
