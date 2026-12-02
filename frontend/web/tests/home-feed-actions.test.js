import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { getFeedPosts } from '@/entities/post'
import { FEED_ITEM_TYPES } from '@/shared/constants'
import { HomeFeed } from '@/widgets/home-feed/ui/HomeFeed'
import { describeRequest, normalizeOpportunity } from '@/entities/opportunity'
import { normalizeSocialPost } from '@/entities/post'
import { opportunityDto, seededClient, signIn, withClient } from './fixtures/marketplaceSession'
import { filterFeedPosts } from '@/widgets/home-feed/model/feedTabs'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const posts = getFeedPosts()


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
