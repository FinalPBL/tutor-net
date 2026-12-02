import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { Navigate } from 'react-router-dom'
import { HomeEntry } from '@/pages/home/ui/HomeEntry'
import { HomePage } from '@/pages/home/ui/HomePage'
import { logout } from '@/entities/session'
import { tokenStore } from '@/shared/api'
import { clearLegacyOnboardingState } from '@/entities/onboarding'
import { ROUTES } from '@/shared/config'

vi.mock('@/pages/home/ui/HomePage', () => ({ HomePage: () => null }))

let session
beforeEach(() => {
  vi.stubGlobal('React', React)
  for (const name of ['localStorage', 'sessionStorage']) {
    const values = new Map()
    if (name === 'sessionStorage') session = values
    vi.stubGlobal(name, {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, value),
      removeItem: key => values.delete(key),
    })
  }
  clearLegacyOnboardingState()
})

afterEach(() => {
  logout()
  clearLegacyOnboardingState()
  vi.unstubAllGlobals()
})

test.each(['guest', 'stale unverified preview', 'stale verified preview'])('%s must log in before entering Home', state => {
  if (state !== 'guest') {
    const status = state.includes('unverified') ? 'REGISTERED_UNVERIFIED' : 'EMAIL_VERIFIED'
    session.set('tutornet.ui-preview.onboarding.v2', JSON.stringify({ version: 2, email: 'preview@example.com', status, role: 'learner', learnerProfileCompleted: false, tutorApplication: 'NONE' }))
  }
  const entry = HomeEntry()
  expect(entry.type).toBe(Navigate)
  expect(entry.props).toMatchObject({ to: ROUTES.login, replace: true })
})

test('a real session enters Home until logout', () => {
  tokenStore.set('eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIn0.signature', 'r'.repeat(43))
  expect(HomeEntry().type).toBe(HomePage)
  logout()
  expect(HomeEntry().props.to).toBe(ROUTES.login)
})
