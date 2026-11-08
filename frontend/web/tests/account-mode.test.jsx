import { expect, test } from 'vitest'
import { resolveAccountMode } from '@/features/account-mode/model/accountMode'
const resolve = (roles, application = 'NONE', extra = {}) => resolveAccountMode({ user: { id: 'test', roles }, application, source: 'preview', ...extra })
test.each([['NONE', 'Become a Tutor'], ['DRAFT', 'Continue Tutor Registration'], ['SUBMITTED', 'Application Pending'], ['REJECTED', 'View Application Feedback']])('%s uses shared application label without Tutor Mode', (status, label) => {
  expect(resolve(['learner'], status, { preferredMode: 'tutor' })).toMatchObject({ applicationLabel: label, mode: 'learner', canSwitch: false })
})
test('assigned tutors switch presentation without changing assigned roles', () => {
  const roles = Object.freeze(['learner', 'tutor'])
  expect(resolve(roles, 'APPROVED', { preferredMode: 'tutor' })).toMatchObject({ mode: 'tutor', canSwitch: true, applicationLabel: null })
  expect(resolve(roles, 'APPROVED', { preferredMode: 'learner' }).mode).toBe('learner')
  expect(roles).toEqual(['learner', 'tutor'])
})
test('an approved flag alone never grants tutor mode', () => {
  expect(resolve(['learner'], 'APPROVED', { preferredMode: 'tutor' }).canSwitch).toBe(false)
})
test('static sample cannot establish authorization with a stale preview preference', () => {
  expect(resolve(['tutor'], 'APPROVED', { source: 'sample', preferredMode: 'tutor' })).toMatchObject({ canSwitch: false, mode: 'learner', applicationLabel: 'Become a Tutor' })
})

test('authoritative assigned roles support presentation switching', () => {
  expect(resolve(['learner', 'tutor'], 'NONE', { source: 'authenticated', preferredMode: 'tutor' })).toMatchObject({ canSwitch: true, mode: 'tutor', applicationLabel: null })
})

test('unknown role sources never authorize tutor mode', () => {
  expect(resolve(['tutor'], 'APPROVED', { source: 'untrusted', preferredMode: 'tutor' })).toMatchObject({ isAuthorizedTutor: false, canSwitch: false, mode: 'learner' })
})
test('preview tutor mode requires simulated approval and never authorizes', () => {
  expect(resolve(['tutor'], 'SUBMITTED')).toMatchObject({ canSwitch: false, isAuthorizedTutor: false })
  expect(resolve(['tutor'], 'APPROVED')).toMatchObject({ canSwitch: true, isAuthorizedTutor: false })
})
test('approved application without assigned tutor role links to details', () => {
  expect(resolve(['learner'], 'APPROVED', { source: 'authenticated' })).toMatchObject({ canSwitch: false, applicationLabel: 'View Application Details', applicationStatus: 'Approved' })
})
test('under review is pending without authorization', () => {
  expect(resolve(['learner'], 'UNDER_REVIEW')).toMatchObject({ applicationLabel: 'Application Pending', applicationStatus: 'Under Review', canSwitch: false })
})

test('authenticated onboarding demo shares status without assigning tutor permissions', () => {
  expect(resolve(['tutor'], 'APPROVED', { source: 'authenticated-demo', preferredMode: 'tutor' })).toMatchObject({
    isAuthorizedTutor: false, canSwitch: false, mode: 'learner', applicationStatus: 'Approved',
    applicationLabel: 'View Application Details', user: { roles: ['learner'] },
  })
})
