import { api } from '@/shared/api'

// Profile Service (OpenAPI v0.2.0) through the shared Axios client and the single
// VITE_API_URL. Every call accepts an AbortSignal so a session change can cancel it.
const MERGE_PATCH = { 'Content-Type': 'application/merge-patch+json' }
const PROFILE_PATH = '/api/v1/profiles/me'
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

export async function listEducations({ signal } = {}) {
  return (await api.get(EDUCATIONS_PATH, { signal })).data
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

// Profile directory (PR #93): name, avatar path and role of published profiles only. Lookup takes
// at most 30 ids and silently omits ids that are not visible (unpublished, unknown, no role).
export const DIRECTORY_LOOKUP_MAX = 30
export async function lookupProfiles(userIds, { signal } = {}) {
  return (await api.post('/api/v1/profiles/directory/lookup', { userIds }, { signal })).data
}

// Public learner profile (Profile Service): 404 unless the learner completed a public profile.
export async function getPublicLearner(userId, { signal } = {}) {
  return (await api.get(`/api/v1/learners/${encodeURIComponent(userId)}`, { signal })).data
}

// ---- Tutor extension (Profile Service; every call needs the TUTOR role, 409 TUTOR_NOT_READY
// until the extension exists). `PATCH /profiles/me` with `tutor: { experienceYears, teachingMode }`
// creates it. Any tutor change puts verification back to PENDING (Profile domain rule).
const TUTOR_PATH = `${PROFILE_PATH}/tutor`
const EXPERIENCES_PATH = `${TUTOR_PATH}/experiences`
const CERTIFICATES_PATH = `${TUTOR_PATH}/certificates`
export const BILLING_UNITS = Object.freeze(['HOUR', 'SESSION', 'MONTH'])
// Certificate file links are API paths of the Profile Service that answer with a signed URL.
const CERTIFICATE_FILE_PATH = /^\/api\/v1\/tutors\/[0-9a-fA-F-]{36}\/certificates\/[0-9a-fA-F-]{36}\/file$/

export async function createExperience(experience, { signal } = {}) {
  return (await api.post(EXPERIENCES_PATH, experience, { signal })).data
}
export async function updateExperience(id, patch, { signal } = {}) {
  return (await api.patch(`${EXPERIENCES_PATH}/${encodeURIComponent(id)}`, patch, { headers: MERGE_PATCH, signal })).data
}
export async function deleteExperience(id, { signal } = {}) {
  await api.delete(`${EXPERIENCES_PATH}/${encodeURIComponent(id)}`, { signal })
}

export async function setRate(billingUnit, amount, { signal } = {}) {
  if (!BILLING_UNITS.includes(billingUnit)) throw new Error('Unknown billing unit')
  return (await api.put(`${TUTOR_PATH}/rates/${billingUnit}`, { amount }, { signal })).data
}
export async function deleteRate(billingUnit, { signal } = {}) {
  if (!BILLING_UNITS.includes(billingUnit)) throw new Error('Unknown billing unit')
  await api.delete(`${TUTOR_PATH}/rates/${billingUnit}`, { signal })
}

// Replaces the whole set of teaching areas (Location ids from GET /locations).
export async function setTeachingAreas(locationIds, { signal } = {}) {
  return (await api.put(`${TUTOR_PATH}/teaching-areas`, { locationIds }, { signal })).data
}

// multipart/form-data: `metadata` (JSON text: certificateName, issuer) + `file` (PDF, JPEG or PNG, ≤ 10 MB).
// Become a Tutor (BE-012): DRAFT or REJECTED → PENDING. Answers { verificationStatus }.
export async function submitTutorApplication({ signal } = {}) {
  return (await api.post(`${TUTOR_PATH}/verification-requests`, undefined, { signal })).data
}

export async function createCertificate({ certificateName, issuer, file }, { signal } = {}) {
  const form = new FormData()
  form.append('metadata', JSON.stringify({ certificateName, issuer }))
  form.append('file', file)
  return (await api.post(CERTIFICATES_PATH, form, { signal })).data
}
export async function updateCertificate(id, patch, { signal } = {}) {
  return (await api.patch(`${CERTIFICATES_PATH}/${encodeURIComponent(id)}`, patch, { headers: MERGE_PATCH, signal })).data
}
export async function replaceCertificateFile(id, file, { signal } = {}) {
  const form = new FormData()
  form.append('file', file)
  return (await api.put(`${CERTIFICATES_PATH}/${encodeURIComponent(id)}/file`, form, { signal })).data
}
export async function deleteCertificate(id, { signal } = {}) {
  await api.delete(`${CERTIFICATES_PATH}/${encodeURIComponent(id)}`, { signal })
}
export async function getCertificateLink(filePath, { signal } = {}) {
  if (!CERTIFICATE_FILE_PATH.test(filePath ?? '')) throw new Error('Unexpected certificate path')
  return (await api.get(filePath, { signal })).data
}

// Only a REJECTED tutor profile can be sent for verification again (409 INVALID_STATE otherwise).
export async function requestTutorVerification({ signal } = {}) {
  return (await api.post(`${TUTOR_PATH}/verification-requests`, null, { signal })).data
}

// A REJECTED certificate can be sent for review again (409 INVALID_STATE otherwise).
export async function requestCertificateVerification(id, { signal } = {}) {
  return (await api.post(`${CERTIFICATES_PATH}/${encodeURIComponent(id)}/verification-requests`, null, { signal })).data
}

// Public tutor profile: 404 unless the tutor profile is complete (visibility PUBLIC).
export async function getPublicTutor(userId, { signal } = {}) {
  return (await api.get(`/api/v1/tutors/${encodeURIComponent(userId)}`, { signal })).data
}
