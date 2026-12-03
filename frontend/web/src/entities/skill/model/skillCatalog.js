import { useQuery } from '@tanstack/react-query'
import * as skillApi from '@/entities/skill/api/skillApi'

// The catalog is global (not user-scoped). Only ACTIVE entries with a well-formed id and a
// name are offered, so a form can only submit values the Skill Service published.
export const SKILL_ROOT = 'skill'
export const skillKeys = Object.freeze({
  all: [SKILL_ROOT],
  subjects: () => [SKILL_ROOT, 'subjects', 'active'],
  grades: () => [SKILL_ROOT, 'grades', 'active'],
  allSubjects: () => [SKILL_ROOT, 'subjects', 'all'],
  allGrades: () => [SKILL_ROOT, 'grades', 'all'],
})

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
export function toCatalogOptions(items, { sortBy = 'name' } = {}) {
  if (!Array.isArray(items)) return []
  const seen = new Set()
  const options = []
  for (const item of items) {
    if (!item || item.status !== 'ACTIVE' || typeof item.id !== 'string' || !UUID.test(item.id)) continue
    const name = typeof item.name === 'string' ? item.name.trim() : ''
    if (!name || seen.has(item.id)) continue
    seen.add(item.id)
    options.push({ id: item.id, code: item.code, name, sortOrder: Number.isInteger(item.sortOrder) ? item.sortOrder : null })
  }
  return sortBy === 'sortOrder'
    ? options.sort((a, b) => (a.sortOrder ?? Infinity) - (b.sortOrder ?? Infinity) || a.name.localeCompare(b.name))
    : options.sort((a, b) => a.name.localeCompare(b.name))
}

const CATALOG_STALE_MS = 10 * 60 * 1000
const retry = (count, error) => count < 2 && !(error?.response?.status >= 400 && error?.response?.status < 500)

export function useSubjects() {
  return useQuery({
    queryKey: skillKeys.subjects(),
    queryFn: async ({ signal }) => toCatalogOptions(await skillApi.listSubjects({ signal })),
    staleTime: CATALOG_STALE_MS,
    retry,
  })
}

export function useGrades() {
  return useQuery({
    queryKey: skillKeys.grades(),
    queryFn: async ({ signal }) => toCatalogOptions(await skillApi.listGrades({ signal }), { sortBy: 'sortOrder' }),
    staleTime: CATALOG_STALE_MS,
    retry,
  })
}

// id → { name, active } for every catalog entry, active or not. Displays stored references as
// they are; an inactive entry keeps its name and is flagged, an unknown id stays unresolved.
export function toCatalogLookup(items) {
  const lookup = new Map()
  if (!Array.isArray(items)) return lookup
  for (const item of items) {
    if (!item || typeof item.id !== 'string' || !UUID.test(item.id)) continue
    const name = typeof item.name === 'string' ? item.name.trim() : ''
    if (name && !lookup.has(item.id)) lookup.set(item.id, { name, active: item.status === 'ACTIVE', code: typeof item.code === 'string' ? item.code : null })
  }
  return lookup
}

export function describeCatalogRef(lookup, id, noun) {
  if (!id) return { label: 'Not specified', state: 'missing' }
  const entry = lookup?.get(id)
  if (!entry) return { label: `Unknown ${noun}`, state: 'unknown' }
  return entry.active ? { label: entry.name, state: 'active' } : { label: `${entry.name} (no longer offered)`, state: 'inactive' }
}

export function useSkillLookup() {
  const subjects = useQuery({
    queryKey: skillKeys.allSubjects(),
    queryFn: async ({ signal }) => toCatalogLookup(await skillApi.listSubjects({ signal, activeOnly: false })),
    staleTime: CATALOG_STALE_MS,
    retry,
  })
  const grades = useQuery({
    queryKey: skillKeys.allGrades(),
    queryFn: async ({ signal }) => toCatalogLookup(await skillApi.listGrades({ signal, activeOnly: false })),
    staleTime: CATALOG_STALE_MS,
    retry,
  })
  return { subjects: subjects.data, grades: grades.data, isError: subjects.isError || grades.isError, isPending: subjects.isPending || grades.isPending, refetch: () => { subjects.refetch(); grades.refetch() } }
}
