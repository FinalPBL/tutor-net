import { listGrades, listSubjects } from '@/entities/skill/api/catalogApi'

export { listGrades, listSubjects, SKILL_CATALOG_PAGE_SIZE, SKILL_CATALOG_MAX_PAGES, SKILL_CATALOG_PAGE_LIMIT } from '@/entities/skill/api/catalogApi'

export async function loadMarketplaceCatalog() {
  const [subjects, grades] = await Promise.all([listSubjects(), listGrades()])
  return { subjects, grades }
}
