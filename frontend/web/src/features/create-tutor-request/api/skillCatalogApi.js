import { api } from '@/shared/api'

export const SKILL_CATALOG_PAGE_SIZE = 20
export const SKILL_CATALOG_MAX_PAGES = 1000
export const SKILL_CATALOG_PAGE_LIMIT = 'SKILL_CATALOG_PAGE_LIMIT'

async function list(path, request = api.get, { signal } = {}) {
  const items = []
  const seen = new Set()
  for (let page = 0; page < SKILL_CATALOG_MAX_PAGES; page += 1) {
    const { data } = await request(path, { params: { activeOnly: true, page, size: SKILL_CATALOG_PAGE_SIZE }, signal })
    if (!Array.isArray(data)) throw new Error(`Skill catalog returned an invalid response for ${path}.`)
    let added = 0
    for (const item of data) {
      if (item?.id == null) throw new Error(`Skill catalog returned an invalid record for ${path}.`)
      if (seen.has(item.id)) continue
      seen.add(item.id)
      items.push(item)
      added += 1
    }
    if (data.length < SKILL_CATALOG_PAGE_SIZE || (page > 0 && added === 0)) return items
    if (added === 0) throw new Error(`Skill catalog page ${page} made no progress for ${path}.`)
  }
  const error = new Error(`Skill catalog exceeded ${SKILL_CATALOG_MAX_PAGES} pages for ${path}.`)
  error.code = SKILL_CATALOG_PAGE_LIMIT
  throw error
}

export const listSubjects = (request) => list('/api/v1/subjects', request)
export const listGrades = (request) => list('/api/v1/grades', request)

export async function loadMarketplaceCatalog() {
  const [subjects, grades] = await Promise.all([listSubjects(), listGrades()])
  return { subjects, grades }
}
