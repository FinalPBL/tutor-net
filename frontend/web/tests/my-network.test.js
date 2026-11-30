import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MyNetworkPage } from '@/pages/my-network'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { getFeedPosts } from '@/entities/post'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { getNetwork, getConnectionsCount, resolveInvitation, toggleFollow, dismissRecommendation, selectRecommendations, NETWORK_PEOPLE, getCurrentUser } from '@/entities/user'
import { resetNetwork } from '@/entities/user/model/networkStore'
import * as accountMode from '@/features/account-mode/model/accountMode'

beforeEach(() => { vi.stubGlobal('React', React); resetNetwork() })
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })
// The app always renders under a QueryClientProvider (real Marketplace offers feed the sidebar); queries do not run here.
const render = (element, route = '/network') => renderToStaticMarkup(React.createElement(QueryClientProvider, { client: new QueryClient({ defaultOptions: { queries: { enabled: false } } }) }, React.createElement(MemoryRouter, { initialEntries: [route] }, element)))
const page = () => render(React.createElement(MyNetworkPage))

test('network renders its sections with the learner profile and requests sidebar', () => {
  const markup = page()
  for (const text of ['Connection invitations (3)', 'People you may know', 'Learners &amp; parents near you', 'Follow tutors in Mathematics', 'Network overview', 'Your Connections', 'Quang Huy Nguyen', 'Learner', 'My Requests']) expect(markup).toContain(text)
  expect(markup).not.toContain('Your listed rate')
  expect(markup).not.toContain('Your Applications')
  expect(markup).toContain('data-testid="three-column-layout"')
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
test('accept updates invitations, connections and sidebar counts exactly once', () => {
  expect(resolveInvitation('mai-tran', true)).toBe(true)
  expect(resolveInvitation('mai-tran', true)).toBe(false)
  expect(getNetwork().pendingIds).toHaveLength(2)
  expect(getConnectionsCount(getNetwork())).toBe(9)
  expect(page()).toContain('Connection invitations (2)')
})
test('ignore removes a pending invitation without creating a connection', () => {
  resolveInvitation('mai-tran', false)
  expect(getNetwork().pendingIds).not.toContain('mai-tran')
  expect(getConnectionsCount(getNetwork())).toBe(8)
  expect(resolveInvitation('mai-tran', true)).toBe(false)
})
test('all invitations resolved gives an explicit empty state', () => {
  getNetwork().pendingIds.forEach(id => resolveInvitation(id, false))
  expect(page()).toContain('No pending invitations')
  expect(page()).not.toContain('Accept invitation')
})
test('contacts are unique even when accept is repeated', () => {
  resolveInvitation('mai-tran', true)
  resolveInvitation('mai-tran', true)
  const snapshot = getNetwork()
  expect(new Set(snapshot.connectionIds).size).toBe(snapshot.connectionIds.length)
  const markup = page().split('Your Connections')[1]
  expect(markup.match(/Mai Tran/g)).toHaveLength(1)
})
test('follow and unfollow propagate to Home sidebar and Network', () => {
  const person = NETWORK_PEOPLE[0]
  toggleFollow(person.id)
  expect(page()).toContain(`Unfollow ${person.name}`)
  expect(render(React.createElement(PeopleYouMayKnow, { people: [person] }), '/')).toContain(`Unfollow ${person.name}`)
  toggleFollow(person.id)
  expect(page()).toContain(`Follow ${person.name}`)
})
test('feed author follow shares the same identity as Network', () => {
  const post = getFeedPosts().find(item => item.author.id === 'vinh-tan')
  toggleFollow(post.author.id)
  expect(render(React.createElement(PostCard, { post } ), '/')).toContain('Following')
  expect(page()).toContain('Unfollow Vinh Tan Huynh')
})
test('dismiss hides recommendations in both surfaces without unfollowing or deleting users', () => {
  const person = NETWORK_PEOPLE[0]
  toggleFollow(person.id)
  dismissRecommendation(person.id)
  dismissRecommendation(person.id)
  expect(getNetwork().followedIds).toContain(person.id)
  expect(getNetwork().dismissedIds).toEqual([person.id])
  expect(selectRecommendations(NETWORK_PEOPLE, getNetwork())).not.toContain(person)
  expect(render(React.createElement(PeopleYouMayKnow, { people: [person] }))).not.toContain(person.name)
  expect(NETWORK_PEOPLE).toContain(person)
})
test('accepted users are excluded from recommendations', () => {
  resolveInvitation('mai-tran', true)
  expect(selectRecommendations(NETWORK_PEOPLE, getNetwork()).some(person => person.id === 'mai-tran')).toBe(false)
})
test.each(['/network', '/', '/my-requests'])('navigation derives active state from route %s over stale props', route => {
  const markup = render(React.createElement(AppHeader, { activeId: NAV_IDS.MESSAGING }), route)
  const label = { '/network': 'My Network', '/': 'Home', '/my-requests': 'My Requests' }[route]
  expect(markup).toContain(`aria-label="${label}" aria-current="page"`)
})
test('network connections sidebar uses the route active state', () => {
  expect(page()).toMatch(/<a[^>]*aria-current="page"[^>]*href="\/network"/)
})
test('actions expose keyboard button semantics and specific accessible names', () => {
  const markup = page()
  expect(markup).toContain('aria-label="Accept invitation from Mai Tran"')
  expect(markup).toContain('aria-label="Ignore invitation from Mai Tran"')
  expect(markup).toContain('aria-label="Dismiss recommendation for Ba Khang Huynh"')
  expect(markup).toContain('aria-pressed="false"')
  expect(markup).toContain('focus-visible:outline')
})
test('invitation See all is an expandable button and Home See all has a real destination', () => {
  expect(page()).toMatch(/aria-expanded="false"[^>]*>See all/)
  expect(render(React.createElement(PeopleYouMayKnow, { people: NETWORK_PEOPLE.slice(0, 2) }))).toContain('href="/network"')
})

test('connection presentation keeps aggregate counts without developer explanations', () => {
  const markup = page()
  expect(getConnectionsCount(getNetwork())).toBe(8)
  expect(markup).toContain('You have 8 connections. Stay connected with your learning community.')
  for (const text of ['profiles available', 'preview', 'mock data', '0 connections']) expect(markup).not.toContain(text)
})
test('following and ignoring remain independent from connections', () => {
  toggleFollow('mai-tran')
  resolveInvitation('mai-tran', false)
  expect(getNetwork().followedIds).toContain('mai-tran')
  expect(getConnectionsCount(getNetwork())).toBe(8)
  resolveInvitation('lan-pham', true)
  expect(getNetwork().followedIds).not.toContain('lan-pham')
  expect(getConnectionsCount(getNetwork())).toBe(9)
})
test('network headings and local avatar fallbacks preserve hierarchy', () => {
  const markup = page()
  expect(markup).toMatch(/<h1[^>]*>My Network<\/h1>/)
  expect(markup).toMatch(/<h2[^>]*>Connection invitations/)
  expect(markup).toMatch(/<h2[^>]*>People you may know/)
  expect(markup).toMatch(/<h3[^>]*>Learners &amp; parents near you/)
  expect(markup).toMatch(/network-avatar-[0-3]/)
  expect(markup).toContain('>BK</span>')
})

test('network avatars prefer an available image and derive missing initials', () => {
  const person = NETWORK_PEOPLE[0]
  const original = { ...person }
  try {
    person.avatarUrl = '/test-avatar.png'
    expect(page()).toContain('src="/test-avatar.png" alt="Ba Khang Huynh"')
    delete person.avatarUrl
    delete person.initials
    expect(page()).toContain('>BK</span>')
  } finally {
    Object.keys(person).forEach(key => delete person[key])
    Object.assign(person, original)
  }
})

test.each([0, 1, 12])('count-only connections presentation follows the current mock count %s', count => {
  const user = getCurrentUser()
  const original = user.connectionsCount
  try {
    user.connectionsCount = count
    const markup = page().split('Your Connections')[1]
    expect(markup).toContain(count === 0 ? 'Connect with people to build your learning community.' : `You have ${count} ${count === 1 ? 'connection' : 'connections'}. Stay connected with your learning community.`)
    expect(markup).not.toContain('mock data')
  } finally { user.connectionsCount = original }
})
test('accepted connection profiles include available role and location', () => {
  resolveInvitation('mai-tran', true)
  const markup = page().split('Your Connections')[1]
  expect(markup).toContain('Mai Tran')
  expect(markup).toContain('Parent · Da Nang')
  expect(markup).not.toContain('You have 8 connections')
})
test('following recommendations does not increase connection count', () => {
  const count = getConnectionsCount(getNetwork())
  toggleFollow('p-1')
  expect(getConnectionsCount(getNetwork())).toBe(count)
  expect(page()).toContain(`You have ${count} connections.`)
})
