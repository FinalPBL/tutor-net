// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { describe, expect, test } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { mapFeedItem, toRemoteOpportunityDetail } from '@/features/feed/model/feedItemMapper'
import { RemoteFeedState } from '@/pages/home/ui/HomePage'

const AUTHOR_ID = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'
const POST_ID = '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f'
const OPPORTUNITY_ID = '7f4c1d13-6f80-4c1d-9a7f-5f768b9f1d31'

const feedItem = (overrides = {}) => ({
  itemId: POST_ID,
  itemType: 'SOCIAL_POST',
  sourceId: POST_ID,
  authorUserId: AUTHOR_ID,
  followedAuthor: true,
  publishedAt: '2026-12-14T10:00:00Z',
  payload: { contentPreview: 'A real post from Feed', authorName: 'Mai Tran', likeCount: 4, commentCount: 2 },
  ...overrides,
})

describe('production Feed response mapping', () => {
  test('maps a published social Feed item to the existing post card shape', () => {
    expect(mapFeedItem(feedItem())).toMatchObject({
      id: POST_ID,
      type: 'SOCIAL_POST',
      content: 'A real post from Feed',
      author: { id: AUTHOR_ID, name: 'Mai Tran' },
      engagement: { likes: 4, comments: 2 },
    })
  })

  test('renders a published opportunity payload and links to its actual detail route', () => {
    const item = feedItem({
      itemId: 'b2a7f1c3-0b4d-4c65-9b0a-3a1e8f4d5c6b',
      itemType: 'TUTORING_OPPORTUNITY',
      sourceId: OPPORTUNITY_ID,
      payload: {
        title: 'Math tutoring for Grade 8',
        descriptionPreview: 'Looking for help with algebra.',
        subjectName: 'Mathematics',
        gradeName: 'Grade 8',
        teachingMode: 'ONLINE',
        locationSummary: 'Da Nang',
        feeSummary: '150000 VND / SESSION',
        authorName: 'Learner account',
      },
    })
    const markup = renderToStaticMarkup(<MemoryRouter><RemoteFeedState feed={{ status: 'ready', items: [item], hasMore: false }} /></MemoryRouter>)
    expect(markup).toContain('Math tutoring for Grade 8')
    expect(markup).toContain('Looking for help with algebra.')
    expect(markup).toContain(`href="/opportunity/${OPPORTUNITY_ID}"`)
    expect(markup).not.toContain('Source ')
  })

  test('preserves the published opportunity contract for the deep-link loader', () => {
    const opportunity = { id: OPPORTUNITY_ID, learnerUserId: AUTHOR_ID, title: 'Math tutoring for Grade 8', description: 'Algebra help', status: 'OPEN', teachingMode: 'ONLINE' }
    expect(toRemoteOpportunityDetail(opportunity)).toEqual({ source: 'remote', opportunity })
  })
})
