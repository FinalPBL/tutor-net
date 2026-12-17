// @vitest-environment happy-dom
// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'

vi.mock('@/features/follow-user', () => ({
  FollowButton: ({ person }) => <button data-testid="remote-follow" data-person-id={person.id}>Remote follow</button>,
}))

import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { FEED_ITEM_TYPES } from '@/shared/constants'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => {
  cleanup()
  vi.unstubAllEnvs()
  vi.unstubAllGlobals()
})

const ACTOR_ID = 'a1a1a1a1-1111-4111-8111-111111111111'
const OTHER_ACTOR_ID = 'b2b2b2b2-2222-4222-8222-222222222222'

function authenticateAs(subject) {
  const payload = btoa(JSON.stringify({ sub: subject }))
  vi.stubGlobal('localStorage', {
    getItem: key => key === 'access_token' ? `header.${payload}.signature` : null,
    setItem: vi.fn(),
    removeItem: vi.fn(),
  })
}

const post = authorId => ({
  id: 'post-1',
  type: FEED_ITEM_TYPES.SOCIAL_POST,
  author: { id: authorId, name: 'Mai Tran', initials: 'MT' },
  content: 'A published post',
})

test('feed post uses the actor-fenced FollowButton for a UUID author', () => {
  vi.stubEnv('MODE', 'production')
  authenticateAs(ACTOR_ID)
  render(<MemoryRouter><PostCard post={post('4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31')} onDismiss={vi.fn()} /></MemoryRouter>)

  expect(screen.getByTestId('remote-follow').getAttribute('data-person-id')).toBe('4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31')
})

test('feed post does not offer remote Follow for a non-server identity', () => {
  vi.stubEnv('MODE', 'production')
  authenticateAs(ACTOR_ID)
  render(<MemoryRouter><PostCard post={post('fixture-author')} onDismiss={vi.fn()} /></MemoryRouter>)

  expect(screen.queryByTestId('remote-follow')).toBeNull()
})

test('feed post does not offer remote Follow to its authenticated author', () => {
  vi.stubEnv('MODE', 'production')
  authenticateAs(ACTOR_ID)
  render(<MemoryRouter><PostCard post={post(ACTOR_ID)} onDismiss={vi.fn()} /></MemoryRouter>)

  expect(screen.queryByTestId('remote-follow')).toBeNull()
})

test('feed post does not offer remote Follow without a UUID authenticated actor', () => {
  vi.stubEnv('MODE', 'production')
  authenticateAs('fixture-actor')
  render(<MemoryRouter><PostCard post={post(OTHER_ACTOR_ID)} onDismiss={vi.fn()} /></MemoryRouter>)

  expect(screen.queryByTestId('remote-follow')).toBeNull()
})
