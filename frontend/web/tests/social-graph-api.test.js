import { describe, expect, it } from 'vitest'
import { followUser, listNetwork, listRecommendations, unfollowUser } from '@/entities/user/api/socialGraphApi'

describe('social graph API contract', () => {
  it('follows the authenticated actor through the UUID route', async () => {
    const request = async (path) => ({ data: { changed: true, connected: false }, path })
    await expect(followUser('4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31', request)).resolves.toEqual({ changed: true, connected: false })
  })

  it('unfollows through the same UUID route', async () => {
    const request = async (path) => ({ data: { changed: true, connected: false }, path })
    await expect(unfollowUser('4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31', request)).resolves.toEqual({ changed: true, connected: false })
  })

  it('rejects non-UUID targets before an HTTP request', async () => {
    await expect(followUser('demo-tutor-001', async () => ({ data: {} }))).rejects.toMatchObject({ code: 'INVALID_USER_ID' })
  })

  it('lists actor-owned network IDs with bounded pagination', async () => {
    const request = async (path, config) => ({ data: { items: ['4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'], page: 0, size: 20, hasNext: false }, path, config })
    await expect(listNetwork('connections', {}, request)).resolves.toMatchObject({ items: ['4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'], page: 0, size: 20, hasNext: false })
  })

  it('lists graph recommendations with the published bounded size query', async () => {
    const request = async (path, config) => ({ data: { items: ['4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'], size: 20 }, path, config })
    await expect(listRecommendations({}, request)).resolves.toMatchObject({ items: ['4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'], size: 20 })
  })
})
