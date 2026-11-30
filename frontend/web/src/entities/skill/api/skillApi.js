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
