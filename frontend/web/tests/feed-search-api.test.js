import { describe, expect, it } from 'vitest'
import { getFeed } from '@/features/feed/api/feedApi'
import { searchOpportunities, searchTutors } from '@/features/opportunity-search/api/searchApi'
import { buildOpportunitySearchFilters } from '@/features/opportunity-search/model/useRemoteOpportunitySearch'

describe('Feed and Search controller contracts', () => {
  it('maps selected subject, grade, and single mode to exact Search contract fields', () => {
    const subjectId = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'
    const gradeId = '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f'

    const query = buildOpportunitySearchFilters({
      subjects: ['math'],
      grade: ['8'],
      teachingModes: ['ONLINE'],
      budgetMin: '100000',
      location: 'Hai Chau',
      scheduleDays: ['MONDAY'],
    }, 'algebra', 0, 5, {
      subjects: [{ id: subjectId, code: 'MATH', name: 'Mathematics' }],
      grades: [{ id: gradeId, code: 'GRADE_8', name: 'Grade 8' }],
    })

    expect(query.filters).toEqual({ subjectId: [subjectId], gradeId: [gradeId], mode: 'ONLINE', page: 0, size: 5 })
    expect(query.unsupportedFilters).toEqual(['free-text', 'location', 'price', 'schedule'])
  })

  it('does not serialize multiple selected modes as an invalid scalar', () => {
    const query = buildOpportunitySearchFilters({ subjects: [], grade: [], teachingModes: ['ONLINE', 'OFFLINE'] }, '', 0, 5, null)

    expect(query.filters).toEqual({ page: 0, size: 5 })
    expect(query.unsupportedFilters).toEqual(['teaching-mode'])
  })

  it('requests Feed with bounded limit and optional cursor/type', async () => {
    const request = async (path, config) => {
      expect(path).toBe('/api/v1/feed')
      expect(config.params).toEqual({ itemType: 'SOCIAL_POST', limit: 20, cursor: 'next' })
      return { data: { items: [], nextCursor: null, hasMore: false } }
    }
    await expect(getFeed({ itemType: 'SOCIAL_POST', limit: 20, cursor: 'next' }, request)).resolves.toEqual({ items: [], nextCursor: null, hasMore: false })
  })

  it('forwards an abort signal to the Feed request adapter', async () => {
    const controller = new AbortController()
    let requestConfig
    const request = async (_path, config) => {
      requestConfig = config
      return { data: { items: [], nextCursor: null, hasMore: false } }
    }

    await getFeed({ signal: controller.signal }, request)

    expect(requestConfig.signal).toBe(controller.signal)
  })

  it('serializes Search repeated UUID filters without inventing projection fields', async () => {
    const request = async path => {
      expect(path).toContain('/api/v1/search/tutors?')
      expect(path).toContain('subjectId=4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31')
      expect(path).toContain('subjectId=9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f')
      expect(path).toContain('size=20')
      return { data: { items: [], page: 0, size: 20, hasNext: false } }
    }
    await expect(searchTutors({ subjectId: ['4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31', '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f'], size: 20 }, request)).resolves.toMatchObject({ items: [] })
  })

  it('uses the opportunities Search route for opportunity queries', async () => {
    const request = async path => { expect(path).toContain('/api/v1/search/opportunities?'); return { data: { items: [] } } }
    await expect(searchOpportunities({ page: 0 }, request)).resolves.toEqual({ items: [] })
  })

  it('requests the next Search page through the existing paged API contract', async () => {
    const request = async path => {
      expect(path).toContain('/api/v1/search/opportunities?')
      expect(path).toContain('page=1')
      expect(path).toContain('size=20')
      return { data: { items: [{ id: 'opportunity-2' }], page: 1, size: 20, hasNext: false } }
    }
    await expect(searchOpportunities({ page: 1, size: 20 }, request)).resolves.toMatchObject({ page: 1, hasNext: false })
  })
})
