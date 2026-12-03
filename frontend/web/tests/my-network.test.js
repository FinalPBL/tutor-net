import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { graphKeys } from '@/entities/social-graph'
import { MyNetworkPage } from '@/pages/my-network'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import * as accountMode from '@/features/account-mode/model/accountMode'

beforeEach(() => { vi.stubGlobal('React', React) })
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })
// The app always renders under a QueryClientProvider (real Marketplace offers feed the sidebar); queries do not run here.
const render = (element, route = '/network') => renderToStaticMarkup(React.createElement(QueryClientProvider, { client: new QueryClient({ defaultOptions: { queries: { enabled: false } } }) }, React.createElement(MemoryRouter, { initialEntries: [route] }, element)))
const page = () => render(React.createElement(MyNetworkPage))

test('network keeps its layout; follow lists say they are not available, with no sample people', () => {
  const markup = page()
  expect(markup).toContain('Following, followers and connections')
  expect(markup).not.toContain('Network overview')
  expect(markup).toContain('data-page-columns="left"')
  expect(markup).toContain('data-testid="three-column-layout"')
  expect(markup).toMatch(/<h1[^>]*>My Network<\/h1>/)
  expect(markup).not.toMatch(/Mai Tran|Ba Khang|Accept invitation|Dismiss recommendation|\+ Follow|mutual connections/)
  expect(markup).not.toContain('Your listed rate')
})
// UI-10 (485df109): the sidebar is the personal Workspace; the listed rate card lives on Home only.
test('tutor mode shows the tutor Workspace and navigation, without learner requests', () => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode: 'tutor' })
  const markup = page()
  expect(markup).toContain('aria-label="Personal workspace"')
  expect(markup).toContain('My Applications')
  expect(markup).not.toContain('My Requests')
  expect(markup).not.toContain('Create Request')
  expect(markup).not.toContain('Your listed rate')
})
test.each(['/network', '/', '/find-requests', '/my-applications'])('tutor navigation derives active state from route %s', route => {
  vi.spyOn(accountMode, 'useAccountMode').mockReturnValue({ mode: 'tutor' })
  const markup = render(React.createElement(AppHeader, { activeId: NAV_IDS.MESSAGING }), route)
  const label = { '/network': 'My Network', '/': 'Home', '/find-requests': 'Find Requests', '/my-applications': 'My Applications' }[route]
  expect(markup).toContain(`aria-label="${label}" aria-current="page"`)
})
test.each(['/network', '/', '/my-requests'])('navigation derives active state from route %s over stale props', route => {
  const markup = render(React.createElement(AppHeader, { activeId: NAV_IDS.MESSAGING }), route)
  const label = { '/network': 'My Network', '/': 'Home', '/my-requests': 'My Requests' }[route]
  expect(markup).toContain(`aria-label="${label}" aria-current="page"`)
})
test('network active state comes from the header only; the sidebar does not repeat navigation', () => {
  const markup = page()
  expect(markup).toContain('aria-label="My Network" aria-current="page"')
  expect(markup).not.toMatch(/<a[^>]*href="\/network"/)
})
test('unavailable connections do not create a fake counter or a separate sidebar widget', () => {
  const markup = page()
  expect(markup).toContain('aria-label="Personal workspace"')
  expect(markup).not.toContain('Quick links')
  expect(markup).not.toContain('>Connections<')
  expect((markup.match(/Following, followers and connections lists/g) ?? []).length).toBe(1)
})

test.each(['empty', 'unavailable'])('network keeps %s suggestions distinct and shows one availability note', state => {
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false } } })
  const key = graphKeys.suggestions(null)
  if (state === 'empty') client.setQueryData(key, [])
  else client.getQueryCache().build(client, { queryKey: key }).setState({ status: 'error', fetchStatus: 'idle', error: { response: { status: 503 } } })
  const markup = renderToStaticMarkup(React.createElement(QueryClientProvider, { client }, React.createElement(MemoryRouter, null, React.createElement(MyNetworkPage))))
  expect(markup).toContain(state === 'empty' ? 'No suggestions yet.' : 'Suggestions are not available right now.')
  expect(markup).not.toContain(state === 'empty' ? 'Suggestions are not available right now.' : 'No suggestions yet.')
  expect((markup.match(/Following, followers and connections lists/g) ?? []).length).toBe(1)
})
