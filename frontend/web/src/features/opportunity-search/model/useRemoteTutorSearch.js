import { useQuery } from '@tanstack/react-query'
import { listGrades, listSubjects } from '@/entities/skill/api/catalogApi'
import { searchTutors } from '@/features/opportunity-search/api/searchApi'

export function useRemoteTutorSearch({ actorId, subjectId, gradeId, page, enabled }) {
  const catalog = useQuery({
    queryKey: ['tutor-search-catalog', actorId],
    queryFn: ({ signal }) => Promise.all([
      listSubjects(undefined, { signal }),
      listGrades(undefined, { signal }),
    ]),
    enabled,
    retry: false,
  })
  const tutorSearch = useQuery({
    queryKey: ['tutor-search', actorId, subjectId, gradeId, page],
    queryFn: () => searchTutors({
      ...(subjectId ? { subjectId: [subjectId] } : {}),
      ...(gradeId ? { gradeId: [gradeId] } : {}),
      page,
      size: 20,
    }),
    enabled,
    retry: false,
  })
  return { catalog, tutorSearch }
}
