import { describe, expect, test, vi } from 'vitest'
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return { ...actual, createBrowserRouter: () => null }
})
import { createMemoryRouter } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { LEARNER_PRIMARY_NAV, TUTOR_PRIMARY_NAV, NAV_IDS } from '@/widgets/app-header/model/navItems'
import { ROUTES } from '@/shared/config'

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
