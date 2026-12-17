import { api } from '@/shared/api'

export async function getFeed({ itemType, limit = 20, cursor, signal, expectedEpoch } = {}, request = api.get) {
  if (!Number.isInteger(limit) || limit < 1 || limit > 50) throw new Error('INVALID_FEED_LIMIT')
  const params = { ...(itemType ? { itemType } : {}), limit, ...(cursor ? { cursor } : {}) }
  return (await request('/api/v1/feed', {
    params,
    ...(signal ? { signal } : {}),
    ...(Number.isSafeInteger(expectedEpoch) ? { __expectedSessionEpoch: expectedEpoch } : {}),
  })).data
}
