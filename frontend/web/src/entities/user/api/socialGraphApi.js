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
