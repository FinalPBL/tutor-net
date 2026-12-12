import { api } from '@/shared/api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

function requireUserId(userId) {
  if (!UUID.test(userId)) throw Object.assign(new Error('Social Graph target must be a UUID.'), { code: 'INVALID_USER_ID' })
}

export async function followUser(userId, request = api.put) {
  requireUserId(userId)
  const { data } = await request(`/api/v1/me/following/${encodeURIComponent(userId)}`)
  return data
}

export async function unfollowUser(userId, request = api.delete) {
  requireUserId(userId)
  const { data } = await request(`/api/v1/me/following/${encodeURIComponent(userId)}`)
  return data
}

export async function listNetwork(kind, { page = 0, size = 20 } = {}, request = api.get) {
  if (!['followers', 'following', 'connections'].includes(kind)) throw new Error('INVALID_SOCIAL_GRAPH_QUERY')
  if (!Number.isInteger(page) || page < 0 || !Number.isInteger(size) || size < 1 || size > 100) throw new Error('INVALID_SOCIAL_GRAPH_PAGE')
  const { data } = await request(`/api/v1/me/${kind}`, { params: { page, size } })
  return data
}

export async function listAllNetwork(kind, { size = 100 } = {}) {
  const ids = []
  let page = 0
  let hasNext = true
  while (hasNext) {
    const result = await listNetwork(kind, { page, size })
    ids.push(...(result.items ?? []))
    hasNext = result.hasNext === true
    page += 1
  }
  return [...new Set(ids)]
}
