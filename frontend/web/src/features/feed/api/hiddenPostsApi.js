import { api } from '@/shared/api'

export async function getHiddenPostIds({ signal, expectedEpoch } = {}, request = api.get) {
  const { data } = await request('/api/v1/posts/hidden', {
    ...(signal ? { signal } : {}),
    ...(Number.isSafeInteger(expectedEpoch) ? { __expectedSessionEpoch: expectedEpoch } : {}),
  })
  return Array.isArray(data?.postIds) ? data.postIds.filter(id => typeof id === 'string') : []
}

export async function hidePostRemote(postId, { signal, expectedEpoch } = {}, request = api.put) {
  const config = {
    ...(signal ? { signal } : {}),
    ...(Number.isSafeInteger(expectedEpoch) ? { __expectedSessionEpoch: expectedEpoch } : {}),
  }
  await request(`/api/v1/posts/${encodeURIComponent(postId)}/hidden`, undefined, config)
}

export async function unhidePostRemote(postId, { signal } = {}, request = api.delete) {
  await request(`/api/v1/posts/${encodeURIComponent(postId)}/hidden`, signal ? { signal } : undefined)
}
