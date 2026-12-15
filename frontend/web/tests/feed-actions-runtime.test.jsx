// @vitest-environment happy-dom
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'

vi.mock('@/features/follow-user', () => ({
  FollowButton: ({ person }) => <span data-testid="contract-follow-control">{person.id}</span>,
}))

import { HomeFeed } from '@/widgets/home-feed/ui/HomeFeed'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { FEED_ITEM_TYPES } from '@/shared/constants'

const TARGET = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'
const socialPost = { id: 'post-runtime', type: FEED_ITEM_TYPES.SOCIAL_POST, author: { id: TARGET, name: 'Target User', initials: 'TU', subtitle: 'Tutor' }, content: 'A real post' }

beforeEach(() => { vi.stubGlobal('React', React); window.localStorage.clear() })
afterEach(() => { cleanup(); vi.restoreAllMocks(); vi.unstubAllGlobals() })

test('social PostCard mounts the contract-backed FollowButton for UUID authors', () => {
  render(<MemoryRouter><PostCard post={socialPost} onDismiss={vi.fn()} /></MemoryRouter>)
  expect(screen.getByTestId('contract-follow-control').textContent).toBe(TARGET)
})

test('hidden feed posts remain hidden after HomeFeed remount', () => {
  const view = <MemoryRouter><HomeFeed user={{ id: 'actor-a' }} userInitials="AA" posts={[socialPost]} applications={[]} /></MemoryRouter>
  const first = render(view)
  fireEvent.click(screen.getByRole('button', { name: 'Hide post' }))
  expect(screen.queryByText('A real post')).toBeNull()
  first.unmount()

  render(view)
  expect(screen.queryByText('A real post')).toBeNull()
})
