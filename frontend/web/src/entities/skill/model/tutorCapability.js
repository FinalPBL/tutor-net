import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import * as skillApi from '@/entities/skill/api/skillApi'
import { SKILL_ROOT } from '@/entities/skill/model/skillCatalog'

export const capabilityKey = tutorUserId => [SKILL_ROOT, 'capability', tutorUserId]

// Pairs → the distinct subject and grade ids (the profile shows subjects and grades separately).
export function splitTeachingPairs(capability) {
  const pairs = Array.isArray(capability?.teachingPairs) ? capability.teachingPairs : []
  return {
    pairs,
    subjectIds: [...new Set(pairs.map(pair => pair?.subjectId).filter(Boolean))],
    gradeIds: [...new Set(pairs.map(pair => pair?.gradeId).filter(Boolean))],
  }
}

// The form picks subjects and grades; every chosen subject is declared for every chosen grade.
export function toTeachingPairs(subjectIds, gradeIds) {
  return subjectIds.flatMap(subjectId => gradeIds.map(gradeId => ({ subjectId, gradeId })))
}

const retry = (count, error) => count < 1 && !(error?.response?.status >= 400 && error?.response?.status < 500)

export function useTutorCapability(tutorUserId) {
  return useQuery({
    queryKey: capabilityKey(tutorUserId),
    queryFn: ({ signal }) => skillApi.getTutorCapability(tutorUserId, { signal }),
    enabled: Boolean(tutorUserId),
    retry,
    staleTime: 60_000,
  })
}

// Active named skills; an empty catalog is a valid answer (nothing to offer yet).
export function useSkillCatalog({ activeOnly = true } = {}) {
  return useQuery({
    queryKey: [SKILL_ROOT, 'skills', activeOnly ? 'active' : 'all'],
    queryFn: async ({ signal }) => {
      const items = await skillApi.listSkills({ signal, activeOnly })
      return (Array.isArray(items) ? items : []).filter(item => item?.id && typeof item.name === 'string' && item.name.trim() && (!activeOnly || item.status === 'ACTIVE'))
        .map(item => ({ id: item.id, name: item.name.trim(), active: item.status === 'ACTIVE' })).sort((a, b) => a.name.localeCompare(b.name))
    },
    staleTime: 10 * 60_000,
    retry,
  })
}

export function useDeclareSkills(tutorUserId) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: skillIds => skillApi.declareSkills(tutorUserId, skillIds),
    retry: false,
    onSuccess: data => client.setQueryData(capabilityKey(tutorUserId), data),
  })
}

export function useDeclareTeachingPairs(tutorUserId) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: pairs => skillApi.declareTeachingPairs(tutorUserId, pairs),
    retry: false,
    onSuccess: data => client.setQueryData(capabilityKey(tutorUserId), data),
  })
}
