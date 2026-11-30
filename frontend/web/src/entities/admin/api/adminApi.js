import { api } from '@/shared/api'

// Admin endpoints exactly as routed by the Gateway (`workload.yaml`). Every service authorizes the
// call itself (ADMIN role; Identity also accepts delegated permissions). Identity state changes
// require a non-blank `reason` (≤ 500 characters) that is written to its audit log.
const id = value => encodeURIComponent(value)

// ---- Identity: users ----
// `email` filters by the exact (normalized) email; otherwise every account, oldest first.
export async function listUsers({ email, page = 0, size = 20, signal } = {}) {
  return (await api.get('/api/v1/admin/users', { params: { email: email || undefined, page, size }, signal })).data
}
export async function getUser(userId, { signal } = {}) {
  return (await api.get(`/api/v1/admin/users/${id(userId)}`, { signal })).data
}
const STATE_ACTIONS = Object.freeze(['lock', 'unlock', 'disable', 'enable'])
export async function setUserState(userId, action, reason, { signal } = {}) {
  if (!STATE_ACTIONS.includes(action)) throw new Error('Unknown account action')
  await api.post(`/api/v1/admin/users/${id(userId)}/${action}`, { reason }, { signal })
}
export async function listUserSessions(userId, { signal } = {}) {
  return (await api.get(`/api/v1/admin/users/${id(userId)}/sessions`, { signal })).data
}
export async function revokeUserSessions(userId, reason, { signal } = {}) {
  await api.delete(`/api/v1/admin/users/${id(userId)}/sessions`, { data: { reason }, signal })
}
export async function revokeUserSession(userId, sessionId, reason, { signal } = {}) {
  await api.delete(`/api/v1/admin/users/${id(userId)}/sessions/${id(sessionId)}`, { data: { reason }, signal })
}

// ---- Identity: roles and permissions ----
export async function listRoles({ signal } = {}) {
  return (await api.get('/api/v1/admin/roles', { signal })).data
}
export async function listUserRoles(userId, { signal } = {}) {
  return (await api.get(`/api/v1/admin/users/${id(userId)}/roles`, { signal })).data
}
export async function setUserRole(userId, roleCode, assigned, reason, { signal } = {}) {
  const url = `/api/v1/admin/users/${id(userId)}/roles/${id(roleCode)}`
  if (assigned) await api.put(url, { reason }, { signal })
  else await api.delete(url, { data: { reason }, signal })
}
export async function listPermissions({ signal } = {}) {
  return (await api.get('/api/v1/admin/permissions', { signal })).data
}
export async function listRolePermissions(roleCode, { signal } = {}) {
  return (await api.get(`/api/v1/admin/roles/${id(roleCode)}/permissions`, { signal })).data
}
export async function setRolePermission(roleCode, permissionCode, assigned, reason, { signal } = {}) {
  const url = `/api/v1/admin/roles/${id(roleCode)}/permissions/${id(permissionCode)}`
  if (assigned) await api.put(url, { reason }, { signal })
  else await api.delete(url, { data: { reason }, signal })
}

// ---- Profile: tutor and certificate verification ----
// Pages: { items, page, size, hasNext } (no total). `status`: PENDING | VERIFIED | REJECTED.
export async function listTutorProfiles({ status, page = 0, size = 20, signal } = {}) {
  return (await api.get('/api/v1/admin/profiles', { params: { status: status || undefined, page, size }, signal })).data
}
export async function getAdminProfile(userId, { signal } = {}) {
  return (await api.get(`/api/v1/admin/profiles/${id(userId)}`, { signal })).data
}
export async function decideTutor(userId, status, { signal } = {}) {
  return (await api.post(`/api/v1/admin/tutors/${id(userId)}/verification`, { status }, { signal })).data
}
export async function listCertificates({ status, page = 0, size = 20, signal } = {}) {
  return (await api.get('/api/v1/admin/certificates', { params: { status: status || undefined, page, size }, signal })).data
}
export async function getCertificate(certificateId, { signal } = {}) {
  return (await api.get(`/api/v1/admin/certificates/${id(certificateId)}`, { signal })).data
}
export async function decideCertificate(certificateId, status, { signal } = {}) {
  return (await api.post(`/api/v1/admin/certificates/${id(certificateId)}/verification`, { status }, { signal })).data
}
// Signed link to a tutor's certificate file (ADMIN may read any tutor's file).
export async function getCertificateFileLink(tutorUserId, certificateId, { signal } = {}) {
  return (await api.get(`/api/v1/tutors/${id(tutorUserId)}/certificates/${id(certificateId)}/file`, { signal })).data
}

// ---- Skill catalog (ADMIN writes) ----
const CATALOGS = Object.freeze({ subjects: '/api/v1/subjects', grades: '/api/v1/grades', skills: '/api/v1/skills' })
const catalogPath = kind => { if (!CATALOGS[kind]) throw new Error('Unknown catalog'); return CATALOGS[kind] }
export async function listCatalog(kind, { signal } = {}) {
  return (await api.get(catalogPath(kind), { params: { activeOnly: false }, signal })).data
}
export async function createCatalogItem(kind, body, { signal } = {}) {
  return (await api.post(catalogPath(kind), body, { signal })).data
}
// Subjects accept PATCH only; grades and skills accept PUT or PATCH (all partial updates).
export async function updateCatalogItem(kind, itemId, body, { signal } = {}) {
  return (await api.patch(`${catalogPath(kind)}/${id(itemId)}`, body, { signal })).data
}
export async function listSkillRelationships(skillId, { signal } = {}) {
  return (await api.get(`/api/v1/skills/${id(skillId)}/relationships`, { signal })).data
}
export async function createSkillRelationship({ sourceSkillId, targetSkillId, relationshipType }, { signal } = {}) {
  return (await api.post('/api/v1/skills/relationships', { sourceSkillId, targetSkillId, relationshipType }, { signal })).data
}

// ---- Social Content moderation (ADMIN) ----
// Pages: { items, page, size, totalElements }; hidden items are included with status HIDDEN.
export async function listModerationPosts({ page = 0, size = 20, signal } = {}) {
  return (await api.get('/api/v1/moderation/posts', { params: { page, size }, signal })).data
}
export async function listModerationComments(postId, { page = 0, size = 20, signal } = {}) {
  return (await api.get(`/api/v1/moderation/posts/${id(postId)}/comments`, { params: { page, size }, signal })).data
}
export async function moderate(kind, targetId, hidden, { signal } = {}) {
  if (!['posts', 'comments'].includes(kind)) throw new Error('Unknown moderation target')
  return (await api.post(`/api/v1/${kind}/${id(targetId)}/moderation/${hidden ? 'hide' : 'restore'}`, null, { signal })).data
}
