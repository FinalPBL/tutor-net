import { describe, expect, test, vi } from 'vitest'
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return { ...actual, createBrowserRouter: () => null }
})
import { createMemoryRouter } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { LEARNER_PRIMARY_NAV, TUTOR_PRIMARY_NAV, NAV_IDS } from '@/widgets/app-header/model/navItems'
import { addOpportunity, closeOpportunity, getOpportunities } from '@/entities/opportunity/model/opportunityStore'
import { createTutorRequest, updateTutorRequest } from '@/features/create-tutor-request/model/createTutorRequest'
import { OPPORTUNITY_STATUS, ROLES, TEACHING_MODES } from '@/shared/constants'
import { ROUTES } from '@/shared/config'

const user = { id: 'learner-1', name: 'Learner One', initials: 'LO', roles: [ROLES.LEARNER] }
const values = {
  subjectId: 'math',
  gradeId: '6',
  teachingMode: TEACHING_MODES.ONLINE,
  area: 'Hai Chau',
  budgetMin: '150000',
  budgetMax: '200000',
  days: ['MONDAY'],
  times: ['Evening'],
  description: 'Needs exam preparation.',
}

describe('My Requests navigation', () => {
  test('learner navigation includes My Requests and tutor navigation does not', () => {
    expect(LEARNER_PRIMARY_NAV.map(item => item.id)).toContain(NAV_IDS.MY_REQUESTS)
    expect(TUTOR_PRIMARY_NAV.map(item => item.id)).not.toContain(NAV_IDS.MY_REQUESTS)
  })

  test('registers the My Requests route', () => {
    const router = createMemoryRouter(routeConfig, { initialEntries: [ROUTES.myRequests] })
    expect(router.state.matches.at(-1).route.path).toBe(ROUTES.myRequests)
    router.dispose()
  })
})

describe('request ownership and persistence', () => {
  test('creates an owned request and preserves its identity during edit', async () => {
    const created = await createTutorRequest(user, values, {
      checkQuota: async () => ({ commit() {}, release() {} }),
      save: async opportunity => opportunity,
    })
    const createdAt = created.createdAt
    const edited = await updateTutorRequest(user, created, { ...values, budgetMax: '220000', description: 'Updated request.' }, { save: async opportunity => opportunity })

    expect(edited).toMatchObject({
      id: created.id,
      createdBy: user.id,
      createdAt,
      status: OPPORTUNITY_STATUS.OPEN,
      description: 'Updated request.',
      rate: { max: 220000 },
    })
    expect(getOpportunities()).toContainEqual(edited)
  })

  test('blocks edits by another user', async () => {
    const existing = { id: 'owned', createdBy: user.id, status: OPPORTUNITY_STATUS.OPEN }
    addOpportunity(existing)
    await expect(updateTutorRequest({ ...user, id: 'other' }, existing, values)).rejects.toThrow('own requests')
  })

  test('closing changes the canonical record without deleting it', () => {
    const existing = { id: 'close-me', createdBy: user.id, status: OPPORTUNITY_STATUS.OPEN }
    addOpportunity(existing)
    closeOpportunity(existing.id)
    expect(getOpportunities().find(opportunity => opportunity.id === existing.id)).toEqual({ ...existing, status: OPPORTUNITY_STATUS.CLOSED })
  })

  test('created requests remain eligible for the feed store', async () => {
    const created = await createTutorRequest(user, values, {
      checkQuota: async () => ({ commit() {}, release() {} }),
      save: async opportunity => opportunity,
    })
    expect(getOpportunities().find(opportunity => opportunity.id === created.id).createdBy).toBe(user.id)
  })
})
