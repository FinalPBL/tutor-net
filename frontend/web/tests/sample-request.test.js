import { describe, expect, test } from 'vitest'
import { getPostsForFeed } from '@/features/feed'
import { getOpportunities, updateOpportunity } from '@/entities/opportunity'
import { getFeedPosts } from '@/entities/post'
import { getVisibleRequests } from '@/features/opportunity-filter'
import { OPPORTUNITY_STATUS, TEACHING_MODES } from '@/shared/constants'

const SAMPLE_ID = 'opportunity-sample-learner-math-10'

function getSample() {
  return getOpportunities().find(opportunity => opportunity.id === SAMPLE_ID)
}

describe('sample learner request', () => {
  test('is seeded once with the canonical request shape and no applications', () => {
    const sample = getSample()
    expect(sample).toMatchObject({
      id: SAMPLE_ID,
      createdBy: 'demo-learner-001',
      status: OPPORTUNITY_STATUS.OPEN,
      subjectId: 'math',
      gradeId: '10',
      teachingMode: TEACHING_MODES.HYBRID,
      applicantCount: 0,
    })
    expect(getOpportunities().filter(opportunity => opportunity.id === SAMPLE_ID)).toHaveLength(1)
  })

  test('is represented by the same opportunity in feed fixtures and composed feed', () => {
    const fixture = getFeedPosts().find(post => post.request?.id === SAMPLE_ID)
    const composed = getPostsForFeed().find(post => post.request?.id === SAMPLE_ID)
    expect(fixture?.request).toBe(composed?.request)
    expect(composed?.request).toBe(getSample())
  })

  test('is available to an eligible tutor when it has no application', () => {
    const requests = getVisibleRequests(getPostsForFeed(), [], { showMyApplications: true })
    expect(requests.some(post => post.request?.id === SAMPLE_ID)).toBe(true)
  })

  test('keeps edits on the canonical record and does not restore a closed request', () => {
    const original = getSample()
    updateOpportunity(SAMPLE_ID, { description: 'Updated sample request.' })
    expect(getSample()).toMatchObject({ id: SAMPLE_ID, description: 'Updated sample request.' })
    updateOpportunity(SAMPLE_ID, { status: OPPORTUNITY_STATUS.CLOSED })
    expect(getSample()).toMatchObject({ id: SAMPLE_ID, status: OPPORTUNITY_STATUS.CLOSED, description: 'Updated sample request.' })
    updateOpportunity(SAMPLE_ID, original)
  })
})
