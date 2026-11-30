import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { getFeedPosts } from '@/entities/post'
import { FEED_ITEM_TYPES, OPPORTUNITY_STATUS } from '@/shared/constants'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { HomeFeed } from '@/widgets/home-feed/ui/HomeFeed'
import { describeRequest, normalizeOpportunity } from '@/entities/opportunity'
import { normalizeSocialPost } from '@/entities/post'
import { opportunityDto, seededClient, signIn, withClient } from './fixtures/marketplaceSession'
import { filterFeedPosts } from '@/widgets/home-feed/model/feedTabs'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const posts = getFeedPosts()
const render = post => renderToStaticMarkup(React.createElement(MemoryRouter, null,
  React.createElement(PostCard, {
    post,
    offer: undefined,
    applications: [],
    onDismiss: vi.fn(),
    onApply: vi.fn(),
    onWithdraw: vi.fn(),
    onSend: vi.fn(),
    onOpen: vi.fn(),
  })))

test('Social Post keeps Like, Comment, counts, Save, and Share actions', () => {
  const socialPost = posts.find(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST)
  const markup = render(socialPost)
  expect(markup).toContain('aria-label="Like"')
  expect(markup).toContain('aria-label="Comment"')
  expect(markup).toContain(`${socialPost.engagement.likes} likes`)
  expect(markup).toContain(`${socialPost.engagement.comments} comments`)
  expect(markup).toContain('aria-label="Save"')
  expect(markup).toContain('aria-label="Share"')
})

test('Tutoring Request keeps Save, Share, Follow, details, and Apply without social engagement actions', () => {
  const requestPost = posts.find(post => post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY && post.request.status === OPPORTUNITY_STATUS.OPEN)
  const markup = render(requestPost)
  expect(markup).not.toContain('aria-label="Like"')
  expect(markup).not.toContain('aria-label="Comment"')
  expect(markup).not.toMatch(/\d+ likes/)
  expect(markup).not.toMatch(/\d+ comments/)
  expect(markup).toContain('aria-label="Save"')
  expect(markup).toContain('aria-label="Share"')
  expect(markup).toContain('+ Follow')
  expect(markup).toContain('aria-label="Hide post"')
  expect(markup).toContain('>Apply</button>')
})

test('feed tab filtering uses the post discriminator without changing source data', () => {
  const tutoringRequests = filterFeedPosts(posts, FEED_ITEM_TYPES.TUTORING_OPPORTUNITY)
  const communityPosts = filterFeedPosts(posts, FEED_ITEM_TYPES.SOCIAL_POST)
  expect(tutoringRequests.length).toBeGreaterThan(0)
  expect(communityPosts.length).toBeGreaterThan(0)
  expect(tutoringRequests.every(post => post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY)).toBe(true)
  expect(communityPosts.every(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST)).toBe(true)
  expect(filterFeedPosts(posts, 'all')).toEqual(posts)
})

test('home feed renders accessible tabs and all posts by default', () => {
  // Real-shaped items: one Social Content post and one OPEN Marketplace request.
  signIn(['TUTOR'])
  const post = normalizeSocialPost({ id: 'p1', authorUserId: 'someone', content: 'Hello', createdAt: '2026-11-30T10:00:00Z', likeCount: 2, commentCount: 1, likedByActor: false })
  const request = normalizeOpportunity(opportunityDto(1))
  const items = [
    { id: 'post-p1', type: FEED_ITEM_TYPES.SOCIAL_POST, createdAt: post.createdAt, post },
    { id: 'request-1', type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY, createdAt: 0, request, view: describeRequest(request) },
  ]
  const markup = renderToStaticMarkup(withClient(seededClient(), React.createElement(MemoryRouter, null,
    React.createElement(HomeFeed, { userInitials: 'MT', items }))))
  expect(markup).toContain('role="tablist"')
  expect(markup).toContain('All Posts')
  expect(markup).toContain('Tutoring Requests')
  expect(markup).toContain('Community Posts')
  expect(markup).toContain('aria-selected="true"')
  expect(markup.match(/data-opportunity-id/g).length).toBe(1)
  expect(markup.match(/data-social-post-id/g).length).toBe(1)
  expect(markup).toContain('aria-label="Share"')
})
