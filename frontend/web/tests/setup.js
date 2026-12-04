import { vi } from 'vitest'
import { getFeedPosts as testFeedPosts } from './fixtures/postFixtures'

vi.mock('@/entities/post', async () => {
  const actual = await vi.importActual('@/entities/post')
  return { ...actual, getFeedPosts: () => testFeedPosts() }
})
