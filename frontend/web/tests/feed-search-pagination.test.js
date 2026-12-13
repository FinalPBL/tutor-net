import { describe, expect, test } from 'vitest'
import { appendFeedPage } from '@/features/feed/model/useRemoteFeed'
import { appendOpportunitySearchPage } from '@/features/opportunity-search/model/useRemoteOpportunitySearch'

describe('live Feed and Search page continuation', () => {
  test('Feed appends unique cursor results and stops when the API clears continuation', () => {
    const current = {
      status: 'ready',
      items: [{ itemId: 'feed-1' }],
      nextCursor: 'cursor-2',
      hasMore: true,
      isLoadingMore: true,
      error: null,
      loadMoreError: null,
    }

    expect(appendFeedPage(current, {
      items: [{ itemId: 'feed-1' }, { itemId: 'feed-2' }],
      nextCursor: null,
      hasMore: false,
    })).toMatchObject({
      status: 'ready',
      items: [{ itemId: 'feed-1' }, { itemId: 'feed-2' }],
      nextCursor: null,
      hasMore: false,
      isLoadingMore: false,
      error: null,
      loadMoreError: null,
    })
  })

  test('Search appends unique results and keeps the server next-page envelope', () => {
    const current = {
      status: 'ready',
      items: [{ id: 'opportunity-1' }],
      page: 0,
      size: 20,
      hasNext: true,
      isLoadingMore: true,
      error: null,
      loadMoreError: null,
    }

    expect(appendOpportunitySearchPage(current, {
      items: [{ id: 'opportunity-1' }, { id: 'opportunity-2' }],
      page: 1,
      size: 20,
      hasNext: false,
    })).toMatchObject({
      status: 'ready',
      items: [{ id: 'opportunity-1' }, { id: 'opportunity-2' }],
      page: 1,
      size: 20,
      hasNext: false,
      isLoadingMore: false,
      error: null,
      loadMoreError: null,
    })
  })
})
