import { vi } from 'vitest'
import { getFeedPosts as testFeedPosts } from './fixtures/postFixtures'
import { APPLICATIONS } from './fixtures/applicationFixtures'
import { CURRENT_USER, SUGGESTED_PEOPLE } from './fixtures/userFixtures'

vi.mock('@/entities/post', async () => {
  const actual = await vi.importActual('@/entities/post')
  const postStore = await vi.importActual('./fixtures/postStore')
  return { ...actual, getFeedPosts: () => testFeedPosts(), ...postStore }
})

vi.mock('@/entities/opportunity', async () => {
  const actual = await vi.importActual('@/entities/opportunity')
  return { ...actual, getApplications: () => APPLICATIONS.map(application => ({ ...application, rate: { ...application.rate } })) }
})

vi.mock('@/entities/user/api/userApi', async () => {
  const actual = await vi.importActual('@/entities/user/api/userApi')
  return { ...actual, getCurrentUser: () => CURRENT_USER, getSuggestedPeople: () => SUGGESTED_PEOPLE.map(person => ({ ...person })) }
})

vi.mock('@/entities/user/model/networkStore', async () => vi.importActual('./fixtures/networkStore'))
vi.mock('@/entities/opportunity/model/opportunityStore', async () => vi.importActual('./fixtures/opportunityStore'))
