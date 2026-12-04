import { api } from '@/shared/api'

const REPEATED_ID_KEYS = new Set(['subjectId', 'gradeId', 'areaId'])
const ALLOWED_KEYS = new Set([
  'subjectId', 'gradeId', 'areaId', 'mode', 'minPrice', 'maxPrice', 'currency', 'billingUnit',
  'availableFrom', 'availableTo', 'minRating', 'sort', 'page', 'size',
])

function searchPath(resource, filters = {}) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(filters)) {
    if (!ALLOWED_KEYS.has(key) || value == null || value === '') continue
    const values = REPEATED_ID_KEYS.has(key) && Array.isArray(value) ? value : [value]
    for (const entry of values) query.append(key, String(entry))
  }
  const encoded = query.toString()
  return `/api/v1/search/${resource}${encoded ? `?${encoded}` : ''}`
}

export async function searchTutors(filters, request = api.get) {
  return (await request(searchPath('tutors', filters))).data
}

export async function searchOpportunities(filters, request = api.get) {
  return (await request(searchPath('opportunities', filters))).data
}
