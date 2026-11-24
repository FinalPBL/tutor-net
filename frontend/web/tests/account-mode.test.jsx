import { expect, test } from 'vitest'
import { resolveAccountMode } from '@/features/account-mode/model/accountMode'
// Default source is a real Identity session; roles come from Identity only.
const resolve = (roles, application = 'NONE', extra = {}) => resolveAccountMode({ user: { id: 'test', roles }, application, source: 'authenticated', ...extra })

test.each([['NONE', 'Become a Tutor'], ['DRAFT', 'Continue Tutor Registration'], ['SUBMITTED', 'Application Pending'], ['UNDER_REVIEW', 'Application Pending'], ['REJECTED', 'View Application Feedback']])('%s uses shared application label without Tutor Mode', (status, label) => {
  expect(resolve(['learner'], status, { preferredMode: 'tutor' })).toMatchObject({ applicationLabel: label, mode: 'learner', canSwitch: false, isAuthorizedTutor: false })
})
test('assigned tutors switch presentation without changing assigned roles', () => {
  const roles = Object.freeze(['learner', 'tutor'])
  expect(resolve(roles, 'NONE', { preferredMode: 'tutor' })).toMatchObject({ mode: 'tutor', canSwitch: true, isAuthorizedTutor: true, applicationLabel: null })
  expect(resolve(roles, 'NONE', { preferredMode: 'learner' }).mode).toBe('learner')
  expect(roles).toEqual(['learner', 'tutor'])
})
test('assigned tutors default to Tutor mode without a saved preference', () => {
  expect(resolve(['learner', 'tutor']).mode).toBe('tutor')
  expect(resolve(['learner']).mode).toBe('learner')
})
test('an approved application flag alone never grants tutor mode', () => {
  expect(resolve(['learner'], 'APPROVED', { preferredMode: 'tutor' })).toMatchObject({ canSwitch: false, mode: 'learner', isAuthorizedTutor: false, applicationLabel: 'View Application Details', applicationStatus: 'Approved' })
})
test('static sample cannot establish authorization and ignores application state', () => {
  expect(resolve(['tutor'], 'APPROVED', { source: 'sample', preferredMode: 'tutor' })).toMatchObject({ canSwitch: false, mode: 'learner', applicationLabel: 'Become a Tutor', user: { roles: ['learner'] } })
})
test.each(['preview', 'authenticated-account', 'authenticated-demo', 'untrusted', undefined])('source %s is never a role source (removed demo identities)', source => {
  for (const application of ['NONE', 'DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED']) {
    expect(resolve(['learner', 'tutor'], application, { source, preferredMode: 'tutor' })).toMatchObject({
      isAuthorizedTutor: false, canSwitch: false, mode: 'learner', user: { roles: ['learner'] },
    })
  }
})
test('under review is pending without authorization', () => {
  expect(resolve(['learner'], 'UNDER_REVIEW')).toMatchObject({ applicationLabel: 'Application Pending', applicationStatus: 'Under Review', canSwitch: false })
})
