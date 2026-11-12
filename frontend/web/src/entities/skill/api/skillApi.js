import { api } from '@/shared/api'

async function getActiveCatalog(path) {
  const { data } = await api.get(path, { params: { activeOnly: true } })
  if (!Array.isArray(data)) throw new Error('Skill catalog response was not a list.')
  return data.filter(item => item?.status === 'ACTIVE')
}

export function getActiveSubjects() {
  return getActiveCatalog('/api/v1/subjects')
}

export function getActiveGrades() {
  return getActiveCatalog('/api/v1/grades')
}
