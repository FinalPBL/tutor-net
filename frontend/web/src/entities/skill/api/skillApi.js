import { api } from '@/shared/api'

// Skill Service catalog reads (SubjectController / GradeController, GET only) through the shared
// Axios client and the single VITE_API_URL. Ids are Skill UUIDs; the FE never invents them.
// `activeOnly: false` returns inactive entries too: needed to show a stored request whose subject
// or grade was later deactivated. Forms offer active entries only.
export async function listSubjects({ signal, activeOnly = true } = {}) {
  return (await api.get('/api/v1/subjects', { params: { activeOnly }, signal })).data
}

export async function listGrades({ signal, activeOnly = true } = {}) {
  return (await api.get('/api/v1/grades', { params: { activeOnly }, signal })).data
}

// Tutor capability (TutorCapabilityController): { tutorUserId, teachingPairs: [{ subjectId, gradeId }],
// skillIds, updatedAt }. Readable by any signed-in user; only the tutor (TUTOR role, own id) can
// replace it. PUT replaces the whole set; unknown subject or grade ids answer 404.
export async function getTutorCapability(tutorUserId, { signal } = {}) {
  return (await api.get(`/api/v1/tutors/${encodeURIComponent(tutorUserId)}/capabilities`, { signal })).data
}
export async function declareTeachingPairs(tutorUserId, teachingPairs, { signal } = {}) {
  return (await api.put(`/api/v1/tutors/${encodeURIComponent(tutorUserId)}/teaching-pairs`, { teachingPairs }, { signal })).data
}

// Named skills catalog ({ id, name, description, status, subjectIds }); ADMIN creates entries.
export async function listSkills({ signal, activeOnly = true } = {}) {
  return (await api.get('/api/v1/skills', { params: { activeOnly }, signal })).data
}
// Replaces the tutor's skill set; unknown ids answer 404.
export async function declareSkills(tutorUserId, skillIds, { signal } = {}) {
  return (await api.put(`/api/v1/tutors/${encodeURIComponent(tutorUserId)}/skills`, { skillIds }, { signal })).data
}
