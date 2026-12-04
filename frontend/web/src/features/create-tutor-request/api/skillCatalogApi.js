import { api } from '@/shared/api'

async function list(path, request = api.get) {
  const { data } = await request(path, { params: { activeOnly: true } })
  if (!Array.isArray(data)) throw new Error(`Skill catalog returned an invalid response for ${path}.`)
  return data
}

export const listSubjects = (request) => list('/api/v1/subjects', request)
export const listGrades = (request) => list('/api/v1/grades', request)

export async function loadMarketplaceCatalog() {
  const [subjects, grades] = await Promise.all([listSubjects(), listGrades()])
  return { subjects, grades }
}
