import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, test, vi } from 'vitest'

vi.mock('@tanstack/react-query', () => ({ useQuery: vi.fn(), useQueryClient: vi.fn() }))
vi.mock('@/entities/session', () => ({
  isLoggedIn: vi.fn(() => true),
  getCurrentIdentity: vi.fn(),
}))
vi.mock('@/entities/onboarding', () => ({
  useMockOnboarding: vi.fn(() => null),
  TUTOR_APPLICATION: { NONE: 'NONE' },
  ONBOARDING_STATUS: { EMAIL_VERIFIED: 'EMAIL_VERIFIED' },
  startMockTutorApplication: vi.fn(),
}))
vi.mock('@/features/account-mode/model/accountMode', () => ({
  useAccountMode: vi.fn(() => ({
    source: 'authenticated',
    user: { id: 'identity-user', name: 'Backend Identity', initials: 'BI', email: 'identity@example.test', roles: ['LEARNER'] },
    application: 'NONE',
    applicationLabel: null,
    applicationStatus: 'Not Applied',
  })),
}))
vi.mock('@/entities/profile', () => ({ getMyProfile: vi.fn(), updateMyProfile: vi.fn() }))
vi.mock('@/features/edit-profile/ui/EditProfileForm', () => ({ EditProfileForm: () => null }))
vi.mock('@/widgets/app-header', () => ({ AppHeader: () => null, NAV_IDS: { ME: 'me' } }))
vi.mock('@/shared/ui', () => {
  const Pass = ({ children }) => children
  return {
    Avatar: () => null,
    Badge: () => null,
    Card: Pass,
    Dialog: Pass,
    GraduationCapIcon: () => null,
    PillButton: Pass,
  }
})

import { useQuery, useQueryClient } from '@tanstack/react-query'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'

function renderPage() {
  return renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(MyProfilePage)))
}

beforeEach(() => {
  vi.clearAllMocks()
  useQueryClient.mockReturnValue({ setQueryData: vi.fn() })
})

describe('authenticated Profile integration', () => {
  test('renders without authenticated demo preview and uses Identity/Profile data only', () => {
    useQuery.mockImplementation(({ queryKey }) => queryKey[0] === 'profile'
      ? { data: { fullName: 'Real Profile Name', bio: 'Real biography', location: { district: 'Hai Chau', province: 'Da Nang' } }, isLoading: false, isError: false }
      : { data: { userId: 'identity-user', email: 'real@example.test', roles: ['LEARNER'] }, isLoading: false, isError: false })

    const markup = renderPage()

    expect(markup).toContain('Real Profile Name')
    expect(markup).toContain('Real biography')
    expect(markup).not.toContain('Learner preview')
    expect(markup).not.toContain('Email verified (mock)')
    expect(markup).not.toContain('Complete (mock)')
  })

  test('shows loading state and prevents profile editing while Identity/Profile data loads', () => {
    useQuery.mockImplementation(() => ({ data: undefined, isLoading: true, isError: false }))

    const markup = renderPage()

    expect(markup).toContain('Loading your profile')
    expect(markup).not.toContain('Edit Profile')
    expect(markup).not.toContain('Not added yet')
  })

  test('shows retry action when Profile loading fails without sample fallback', () => {
    const refetch = vi.fn()
    useQuery.mockImplementation(() => ({ data: undefined, isLoading: false, isError: true, refetch }))

    const markup = renderPage()

    expect(markup).toContain('Could not load your identity or profile')
    expect(markup).toContain('Retry')
    expect(markup).not.toContain('Learner preview')
  })
})
