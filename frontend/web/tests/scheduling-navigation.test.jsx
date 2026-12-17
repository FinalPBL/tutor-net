/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'

const { actorId } = vi.hoisted(() => ({ actorId: '11111111-1111-4111-8111-111111111111' }))

vi.mock('@/features/account-mode/model/accountMode', () => ({ useAccountMode: () => ({ mode: 'learner', user: { id: actorId, initials: 'LL' } }) }))
vi.mock('@/entities/conversation', () => ({ useConversations: () => [], getUnreadMessageCount: () => 0 }))
vi.mock('@/entities/notification', () => ({ useNotificationUnreadCount: () => ({ status: 'ready', count: 0 }) }))
vi.mock('@/entities/session', () => ({ logout: vi.fn() }))
vi.mock('@/entities/onboarding', () => ({ resetMockOnboarding: vi.fn() }))
vi.mock('@/entities/user', () => ({ useInboxActorId: () => actorId }))

import { AppHeader } from '@/widgets/app-header/ui/AppHeader'

function CurrentPath() {
  const { pathname } = useLocation()
  return <output aria-label="Current path">{pathname}</output>
}

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('Scheduling navigation', () => {
  it('opens the protected sessions route from account navigation', () => {
    render(<MemoryRouter initialEntries={['/']}><AppHeader logoSrc="/logo.svg" /><CurrentPath /></MemoryRouter>)
    fireEvent.click(screen.getByRole('button', { name: 'Sessions' }))
    expect(screen.getByLabelText('Current path').textContent).toBe('/sessions')
  })
})
