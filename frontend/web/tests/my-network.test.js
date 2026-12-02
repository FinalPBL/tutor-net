import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MyNetworkPage } from '@/pages/my-network'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import * as accountMode from '@/features/account-mode/model/accountMode'

beforeEach(() => { vi.stubGlobal('React', React) })
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })
// The app always renders under a QueryClientProvider (real Marketplace offers feed the sidebar); queries do not run here.
const render = (element, route = '/network') => renderToStaticMarkup(React.createElement(QueryClientProvider, { client: new QueryClient({ defaultOptions: { queries: { enabled: false } } }) }, React.createElement(MemoryRouter, { initialEntries: [route] }, element)))
const page = () => render(React.createElement(MyNetworkPage))

test('Wave 0: network keeps its layout and says connections are not available, with no sample people', () => {
  const markup = page()
  expect(markup).toContain('Connections are not available yet')
  expect(markup).toContain('Network overview')
  expect(markup).toContain('data-testid="three-column-layout"')
  expect(markup).toMatch(/<h1[^>]*>My Network<\/h1>/)
  expect(markup).not.toMatch(/Mai Tran|Ba Khang|Accept invitation|Dismiss recommendation|\+ Follow|mutual connections/)
  expect(markup).not.toContain('Your listed rate')
})
test('tutor mode retains the applications sidebar and hides learner requests', () => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode: 'tutor' })
  const markup = page()
  expect(markup).toContain('Your listed rate')
  expect(markup).toContain('Your Applications')
  expect(markup).not.toContain('My Requests')
})
test.each(['/network', '/', '/find-requests', '/my-applications'])('tutor navigation derives active state from route %s', route => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode: 'tutor' })
  const markup = render(React.createElement(AppHeader, { activeId: NAV_IDS.MESSAGING }), route)
  const label = { '/network': 'My Network', '/': 'Home', '/find-requests': 'Find Requests', '/my-applications': 'Your Applications' }[route]
  expect(markup).toContain(`aria-label="${label}" aria-current="page"`)
})
test.each(['/network', '/', '/my-requests'])('navigation derives active state from route %s over stale props', route => {
  const markup = render(React.createElement(AppHeader, { activeId: NAV_IDS.MESSAGING }), route)
  const label = { '/network': 'My Network', '/': 'Home', '/my-requests': 'My Requests' }[route]
  expect(markup).toContain(`aria-label="${label}" aria-current="page"`)
})
test('network connections sidebar uses the route active state', () => {
  expect(page()).toMatch(/<a[^>]*aria-current="page"[^>]*href="\/network"/)
})
test('the Connections sidebar card shows no invented count', () => {
  const markup = page()
  const card = markup.slice(markup.indexOf('Connections'), markup.indexOf('Connections') + 600)
  expect(card).toContain('Not available yet')
  expect(card).not.toMatch(/>[0-9]+<\/span>/)
})
