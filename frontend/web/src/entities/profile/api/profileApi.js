import { api } from '@/shared/api'

// Profile Service (OpenAPI v0.2.0) through the shared Axios client and the single
// VITE_API_URL. Every call accepts an AbortSignal so a session change can cancel it.
const MERGE_PATCH = { 'Content-Type': 'application/merge-patch+json' }
const PROFILE_PATH = '/api/v1/profiles/me'
const TUTOR_PATH = PROFILE_PATH + '/tutor'

export async function submitTutorApplication() {
  return (await api.post(TUTOR_PATH + '/verification-requests')).data
}

export async function uploadTutorCertificate(file, certificateName) {
  const body = new FormData()
  body.append('metadata', JSON.stringify({ certificateName }))
  body.append('file', file)
  return (await api.post(TUTOR_PATH + '/certificates', body)).data
}

const EDUCATIONS_PATH = `${PROFILE_PATH}/educations`
// Avatar links are API paths of the Profile Service, never arbitrary URLs.
const AVATAR_PATH = /^\/api\/v1\/profiles\/[0-9a-fA-F-]{36}\/avatar$/

export async function getMyProfile({ signal } = {}) {
  return (await api.get(PROFILE_PATH, { signal })).data
}

// JSON Merge Patch: omitted keys stay unchanged, null clears a value.
export async function updateMyProfile(patch, { signal } = {}) {
  return (await api.patch(PROFILE_PATH, patch, { headers: MERGE_PATCH, signal })).data
}

export async function getLocations({ page = 0, size = 100, signal } = {}) {
  return (await api.get('/api/v1/locations', { params: { page, size }, signal })).data
}

// GET /api/v1/locations is paged (`items`, `page`, `size`, `hasNext`; size 1..100). Every page
// is read while `hasNext` is true, so the list is never cut at the first 100 records.
// Guards against a misbehaving response: an empty page ends the list, ids are de-duplicated,
// and more than `maxPages` pages fails the whole list instead of looping or truncating it.
export const LOCATION_PAGE_SIZE = 100
export const LOCATION_MAX_PAGES = 50
export const LOCATION_PAGE_LIMIT = 'LOCATION_PAGE_LIMIT'
export async function listAllLocations({ signal, pageSize = LOCATION_PAGE_SIZE, maxPages = LOCATION_MAX_PAGES } = {}) {
  const items = []
  const seen = new Set()
  for (let page = 0; page < maxPages; page += 1) {
    const data = await getLocations({ page, size: pageSize, signal })
    const batch = Array.isArray(data?.items) ? data.items : []
    for (const item of batch) {
      if (item?.id == null || seen.has(item.id)) continue
      seen.add(item.id)
      items.push(item)
    }
    if (data?.hasNext !== true || batch.length === 0) return { items, page: 0, size: items.length, hasNext: false }
  }
  const error = new Error(`More than ${maxPages} pages of locations`)
  error.code = LOCATION_PAGE_LIMIT
  throw error
}

export async function uploadAvatar(file, { signal } = {}) {
  const form = new FormData()
  form.append('file', file)
  return (await api.put(`${PROFILE_PATH}/avatar`, form, { signal })).data
}

export async function deleteAvatar({ signal } = {}) {
  await api.delete(`${PROFILE_PATH}/avatar`, { signal })
}

// `avatarUrl` is an authenticated API path that answers with a short-lived signed URL.
export async function getAvatarLink(avatarPath, { signal } = {}) {
  if (!AVATAR_PATH.test(avatarPath ?? '')) throw new Error('Unexpected avatar path')
  return (await api.get(avatarPath, { signal })).data
}

export const EDUCATION_PAGE_SIZE = 100
export const EDUCATION_MAX_PAGES = 50
export const EDUCATION_PAGE_LIMIT = 'EDUCATION_PAGE_LIMIT'
export async function listEducations({ signal, pageSize = EDUCATION_PAGE_SIZE, maxPages = EDUCATION_MAX_PAGES } = {}) {
  const items = []
  const seen = new Set()
  for (let page = 0; page < maxPages; page += 1) {
    const { data } = await api.get(EDUCATIONS_PATH, { params: { page, size: pageSize }, signal })
    if (!Array.isArray(data)) throw new Error('Profile returned an invalid education list.')
    let added = 0
    for (const item of data) {
      if (item?.id == null) throw new Error('Profile returned an invalid education record.')
      if (seen.has(item.id)) continue
      seen.add(item.id)
      items.push(item)
      added += 1
    }
    if (data.length < pageSize || (page > 0 && added === 0)) return items
  }
  const error = new Error(`More than ${maxPages} pages of education records`)
  error.code = EDUCATION_PAGE_LIMIT
  throw error
}

export async function createEducation(education, { signal } = {}) {
  return (await api.post(EDUCATIONS_PATH, education, { signal })).data
}

export async function updateEducation(id, patch, { signal } = {}) {
  return (await api.patch(`${EDUCATIONS_PATH}/${encodeURIComponent(id)}`, patch, { headers: MERGE_PATCH, signal })).data
}

export async function deleteEducation(id, { signal } = {}) {
  await api.delete(`${EDUCATIONS_PATH}/${encodeURIComponent(id)}`, { signal })
}
