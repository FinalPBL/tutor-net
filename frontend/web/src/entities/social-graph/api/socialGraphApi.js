import { api } from '@/shared/api'

// Social Graph Service (PR #93): follow / unfollow (PUT / DELETE are idempotent) and people
// suggestions (two follows away, published profiles only). There is no API that lists who the
// viewer follows or is followed by, or says whether the viewer follows a given person.
export async function follow(userId, { signal } = {}) {
  await api.put(`/api/v1/me/following/${encodeURIComponent(userId)}`, undefined, { signal })
}
export async function unfollow(userId, { signal } = {}) {
  await api.delete(`/api/v1/me/following/${encodeURIComponent(userId)}`, { signal })
}
// [{ userId, fullName, avatarUrl, role, mutualFollowing }]
export async function getSuggestions({ signal } = {}) {
  return (await api.get('/api/v1/me/suggestions', { signal })).data
}
