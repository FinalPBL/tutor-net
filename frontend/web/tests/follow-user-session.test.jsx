// @vitest-environment happy-dom

import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { api, tokenStore } from '@/shared/api'
import { listAllNetwork } from '@/entities/user/api/socialGraphApi'
import { getNetwork, hydrateFollowedIds, refreshFollowStatusRemote, resetNetwork, subscribeNetworkSessionEpoch, toggleFollowRemote } from '@/entities/user/model/networkStore'
import { loadRemoteNetwork, useRemoteNetwork } from '@/entities/user/model/useRemoteNetwork'
import { RemoteNetworkView } from '@/pages/my-network/ui/MyNetworkPage'
import { FollowButton } from '@/features/follow-user'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { useInboxActorId, useNetwork } from '@/entities/user'

const ACTOR_A = '11111111-1111-4111-8111-111111111111'
const ACTOR_B = '22222222-2222-4222-8222-222222222222'
const TARGET = '33333333-3333-4333-8333-333333333333'
const OTHER = '44444444-4444-4444-8444-444444444444'
const jwtFor = sub => `header.${btoa(JSON.stringify({ sub }))}.signature`
const page = (items = [], hasNext = false, pageNumber = 0) => ({ data: { items, hasNext, page: pageNumber, size: 20 } })

function NetworkHarness() {
  const actorId = useInboxActorId()
  const loaded = useRemoteNetwork()
  const network = useNetwork()
  return <RemoteNetworkView network={{ ...loaded, following: network.followedIds, connections: network.connectionIds }} actorId={actorId} onRetry={loaded.retry} />
}

function FollowHarness() {
  const actorId = useInboxActorId()
  const network = useNetwork()
  return <RemoteNetworkView network={{ status: 'ready', followers: [TARGET], following: network.followedIds, connections: network.connectionIds, error: null }} actorId={actorId} />
}

let getRequest
let putRequest
let deleteRequest
let serverFollowing
let serverConnections

beforeEach(() => {
  vi.stubEnv('MODE', 'production')
  vi.stubGlobal('React', React)
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? jwtFor(ACTOR_A) : null, setItem() {}, removeItem() {} })
  tokenStore.set(jwtFor(ACTOR_A), null)
  serverFollowing = []
  serverConnections = []
  getRequest = vi.spyOn(api, 'get').mockImplementation(async path => path.includes('/connections') ? page(serverConnections) : path.endsWith('/following') ? page(serverFollowing) : path.includes('/followers') ? page([TARGET]) : page())
  putRequest = vi.spyOn(api, 'put').mockImplementation(async () => {
    serverFollowing = [TARGET]
    serverConnections = [TARGET]
    return { data: { changed: true, connected: true } }
  })
  deleteRequest = vi.spyOn(api, 'delete').mockImplementation(async () => {
    serverFollowing = []
    serverConnections = []
    return { data: { changed: true, connected: false } }
  })
  resetNetwork()
})
afterEach(() => { cleanup(); vi.restoreAllMocks(); vi.unstubAllGlobals(); vi.unstubAllEnvs() })

test('following pagination drains later pages and deduplicates IDs in order', async () => {
  const firstPage = Array.from({ length: 20 }, (_, index) => index === 19 ? TARGET : `${index}`)
  getRequest.mockImplementation(async (_path, { params }) => params.page === 0 ? page(firstPage, true) : page([TARGET, OTHER], false, params.page))
  await expect(listAllNetwork('following')).resolves.toEqual([...firstPage, OTHER])
  expect(getRequest).toHaveBeenCalledTimes(2)
  expect(getRequest.mock.calls.map(([, options]) => options.params.page)).toEqual([0, 1])
  expect(getRequest.mock.calls.map(([, options]) => options.params.size)).toEqual([100, 100])
})

test('ambiguous follow failure reconciles membership from the authoritative paginated list', async () => {
  putRequest.mockImplementationOnce(async () => {
    serverFollowing = [TARGET]
    throw new Error('response lost after commit')
  })
  await expect(toggleFollowRemote(TARGET, ACTOR_A)).rejects.toThrow('response lost after commit')
  expect(getNetwork(ACTOR_A).followedIds).toContain(TARGET)
  expect(putRequest).toHaveBeenCalledTimes(1)
})

test('test mode still sends Follow through the authenticated Social Graph API', async () => {
  vi.stubEnv('MODE', 'test')
  render(<FollowButton person={{ id: TARGET, name: 'Learner' }} />)
  fireEvent.click(await screen.findByRole('button', { name: 'Follow Learner' }))
  await waitFor(() => expect(putRequest).toHaveBeenCalledTimes(1))
  expect(putRequest.mock.calls[0][0]).toBe(`/api/v1/me/following/${TARGET}`)
})

test('remote Follow rejects self-targets before calling Social Graph', async () => {
  await expect(toggleFollowRemote(ACTOR_A, ACTOR_A)).rejects.toMatchObject({ code: 'SELF_FOLLOW' })
  expect(putRequest).not.toHaveBeenCalled()
  expect(deleteRequest).not.toHaveBeenCalled()
})

test('People You May Know omits the authenticated actor from recommendations', () => {
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(PeopleYouMayKnow, {
    people: [{ id: ACTOR_A, name: 'Signed-in tutor', initials: 'ST' }, { id: TARGET, name: 'Other tutor', initials: 'OT' }],
  })))
  expect(markup).not.toContain('Signed-in tutor')
  expect(markup).toContain('Other tutor')
})

test('Network does not expose Follow when the supplied actor differs from the bearer subject', () => {
  const markup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [TARGET], following: [], connections: [], error: null }, actorId: ACTOR_B,
  }))
  expect(markup).not.toContain(`aria-label="Follow User ${TARGET}"`)
})

test('changed false still reconciles a committed follow and applies connected state', async () => {
  serverConnections = [TARGET]
  putRequest.mockImplementationOnce(async () => {
    serverFollowing = [TARGET]
    serverConnections = [TARGET]
    return { data: { changed: false, connected: true } }
  })
  await toggleFollowRemote(TARGET, ACTOR_A)
  expect(getNetwork(ACTOR_A).followedIds).toContain(TARGET)
  expect(getNetwork(ACTOR_A).connectionIds).toContain(TARGET)
  await toggleFollowRemote(TARGET, ACTOR_A)
  expect(deleteRequest).toHaveBeenCalledTimes(1)
})

test('failed successful-response reconciliation keeps the action unknown until retry resolves it', async () => {
  getRequest.mockRejectedValueOnce(new Error('network list unavailable'))
  await expect(toggleFollowRemote(TARGET, ACTOR_A)).rejects.toMatchObject({ code: 'SOCIAL_GRAPH_STATUS_UNKNOWN' })
  expect(getNetwork(ACTOR_A).unknownFollowIds).toContain(TARGET)
  expect(getNetwork(ACTOR_A).followedIds).not.toContain(TARGET)
  const unknownMarkup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [TARGET], following: [], connections: [], error: null }, actorId: ACTOR_A,
  }))
  expect(unknownMarkup).toContain('Follow status unknown for User')
  expect(unknownMarkup).toContain('Status unavailable')
  expect(unknownMarkup).toContain('Retry status check')
  serverFollowing = [TARGET]
  await expect(refreshFollowStatusRemote(TARGET, ACTOR_A)).resolves.toBe(true)
  expect(getNetwork(ACTOR_A).unknownFollowIds).not.toContain(TARGET)
  expect(getNetwork(ACTOR_A).followedIds).toContain(TARGET)
})

test('mounted ambiguous changed:false response offers status retry and resolves to Unfollow', async () => {
  serverFollowing = [TARGET]
  putRequest.mockResolvedValueOnce({ data: { changed: false, connected: false } })
  getRequest.mockRejectedValueOnce(new Error('reconciliation unavailable'))
  render(<FollowHarness />)
  fireEvent.click(screen.getByRole('button', { name: `Follow User ${TARGET}` }))
  const retry = await screen.findByRole('button', { name: 'Retry status check' })
  expect(screen.getByRole('button', { name: `Follow status unknown for User ${TARGET}` }).disabled).toBe(true)
  fireEvent.click(retry)
  const unfollowButtons = await screen.findAllByRole('button', { name: `Unfollow User ${TARGET}` })
  expect(unfollowButtons).toHaveLength(2)
  expect(unfollowButtons.every(button => button.getAttribute('aria-pressed') === 'true')).toBe(true)
})

test('the rendered Following list reflects successful follow and unfollow mutations', async () => {
  await toggleFollowRemote(TARGET, ACTOR_A)
  const followedMarkup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [], following: getNetwork(ACTOR_A).followedIds, connections: getNetwork(ACTOR_A).connectionIds, error: null }, actorId: ACTOR_A,
  }))
  expect(followedMarkup).toContain(`Unfollow User ${TARGET}`)
  expect(followedMarkup).toContain(`<span>User ${TARGET}</span>`)
  await toggleFollowRemote(TARGET, ACTOR_A)
  expect(deleteRequest).toHaveBeenCalledTimes(1)
  const unfollowedMarkup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [], following: getNetwork(ACTOR_A).followedIds, connections: getNetwork(ACTOR_A).connectionIds, error: null }, actorId: ACTOR_A,
  }))
  expect(unfollowedMarkup).toContain('No following yet.')
  expect(unfollowedMarkup).not.toContain(`User ${TARGET}`)
})

test('connected response refreshes the rendered Connections list on follow and unfollow', async () => {
  await toggleFollowRemote(TARGET, ACTOR_A)
  expect(getNetwork(ACTOR_A).connectionIds).toEqual([TARGET])
  const connected = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [], following: getNetwork(ACTOR_A).followedIds, connections: getNetwork(ACTOR_A).connectionIds, error: null }, actorId: ACTOR_A,
  }))
  expect(connected).toContain(`<h2 class="text-lg font-semibold text-stone-900">Connections</h2><ul`)
  expect(connected).toContain(`<span>User ${TARGET}</span>`)
  await toggleFollowRemote(TARGET, ACTOR_A)
  expect(getNetwork(ACTOR_A).connectionIds).toEqual([])
  const disconnected = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [], following: getNetwork(ACTOR_A).followedIds, connections: getNetwork(ACTOR_A).connectionIds, error: null }, actorId: ACTOR_A,
  }))
  expect(disconnected).toContain('No connections yet.')
})

test('mounted Follow/Unfollow updates the rendered Connections section from connected', async () => {
  render(<FollowHarness />)
  fireEvent.click(screen.getByRole('button', { name: `Follow User ${TARGET}` }))
  await screen.findAllByRole('button', { name: `Unfollow User ${TARGET}` })
  const connections = () => within(screen.getByRole('heading', { name: 'Connections' }).closest('section'))
  await waitFor(() => expect(connections().getByText(`User ${TARGET}`)).not.toBeNull())
  fireEvent.click(screen.getAllByRole('button', { name: `Unfollow User ${TARGET}` })[0])
  await waitFor(() => expect(connections().getByText('No connections yet.')).not.toBeNull())
})

test('a failed network load exposes a visible retry action', async () => {
  getRequest.mockRejectedValueOnce(new Error('offline'))
  await expect(loadRemoteNetwork(ACTOR_A, tokenStore.epoch)).rejects.toThrow('offline')
  const retry = vi.fn()
  const markup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'error', followers: [], following: [], connections: [], error: new Error('offline') }, actorId: ACTOR_A, onRetry: retry,
  }))
  expect(markup).toContain('role="alert"')
  expect(markup).toContain('Try again')
  const findButton = element => {
    if (!element || typeof element !== 'object') return null
    if (element.type === 'button' && element.props.children === 'Try again') return element
    const children = element.props?.children
    for (const child of Array.isArray(children) ? children : [children]) {
      const found = findButton(child)
      if (found) return found
    }
    return null
  }
  const retryButton = findButton(RemoteNetworkView({
    network: { status: 'error', followers: [], following: [], connections: [], error: new Error('offline') }, actorId: ACTOR_A, onRetry: retry,
  }))
  expect(retryButton).not.toBeNull()
  retryButton.props.onClick()
  expect(retry).toHaveBeenCalledTimes(1)
})

test('same-actor session epoch change notifies subscribers and fences old list responses', async () => {
  let finishOldRequests
  const oldRequests = new Promise(resolve => { finishOldRequests = resolve })
  let requestCount = 0
  getRequest.mockImplementation(async path => {
    requestCount += 1
    if (requestCount <= 3) await oldRequests
    return path.endsWith('/following') ? page([TARGET]) : page()
  })
  const oldEpoch = tokenStore.epoch
  const observedEpochs = []
  const unsubscribe = subscribeNetworkSessionEpoch(() => observedEpochs.push(tokenStore.epoch))
  const staleLoad = loadRemoteNetwork(ACTOR_A, oldEpoch)
  tokenStore.set(jwtFor(ACTOR_A), null)
  const newEpoch = tokenStore.epoch
  expect(observedEpochs).toContain(newEpoch)
  const freshLoad = await loadRemoteNetwork(ACTOR_A, newEpoch)
  finishOldRequests()
  expect(await staleLoad).toBeNull()
  expect(freshLoad).toMatchObject({ actorId: ACTOR_A, epoch: newEpoch, status: 'ready', following: [TARGET] })
  expect(getNetwork(ACTOR_A, newEpoch).followedIds).toEqual([TARGET])
  unsubscribe()
})

test('mounted network hook replaces same-actor load on epoch change and ignores stale result', async () => {
  let releaseOldRequests
  const oldRequests = new Promise(resolve => { releaseOldRequests = resolve })
  let requestCount = 0
  getRequest.mockImplementation(async path => {
    requestCount += 1
    if (requestCount <= 3) {
      await oldRequests
      return path.endsWith('/following') ? page([OTHER]) : page()
    }
    return path.endsWith('/following') ? page([TARGET]) : page()
  })
  render(<NetworkHarness />)
  await waitFor(() => expect(getRequest).toHaveBeenCalledTimes(3))
  const currentEpoch = tokenStore.epoch
  await act(() => { tokenStore.set(jwtFor(ACTOR_A), null) })
  await waitFor(() => expect(getRequest).toHaveBeenCalledTimes(6))
  await screen.findByRole('button', { name: `Unfollow User ${TARGET}` })
  releaseOldRequests()
  await waitFor(() => expect(screen.getByRole('button', { name: `Unfollow User ${TARGET}` })).not.toBeNull())
  expect(tokenStore.epoch).toBeGreaterThan(currentEpoch)
  expect(screen.queryByText(`User ${OTHER}`)).toBeNull()
})

test('mounted list-load error retries the contract requests', async () => {
  getRequest.mockRejectedValueOnce(new Error('offline'))
  render(<NetworkHarness />)
  await screen.findByRole('alert')
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
  await screen.findByRole('button', { name: `Follow User ${TARGET}` })
  expect(getRequest.mock.calls.length).toBeGreaterThan(3)
})

test('a new actor session cannot inherit the previous actor’s followed IDs', () => {
  hydrateFollowedIds(ACTOR_A, [TARGET])
  expect(getNetwork(ACTOR_A).followedIds).toContain(TARGET)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? jwtFor(ACTOR_B) : null, setItem() {}, removeItem() {} })
  tokenStore.set(jwtFor(ACTOR_B), null)
  expect(getNetwork(ACTOR_B).followedIds).not.toContain(TARGET)
})

test('contract UUID rows expose the FollowButton and authoritative following state exposes Unfollow', () => {
  const followerMarkup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [TARGET], following: [], connections: [], error: null }, actorId: ACTOR_A,
  }))
  expect(followerMarkup).toContain(`aria-label="Follow User ${TARGET}"`)
  hydrateFollowedIds(ACTOR_A, [TARGET])
  const followingMarkup = renderToStaticMarkup(React.createElement(RemoteNetworkView, {
    network: { status: 'ready', followers: [], following: [TARGET], connections: [], error: null }, actorId: ACTOR_A,
  }))
  expect(followingMarkup).toContain(`aria-label="Unfollow User ${TARGET}"`)
  expect(followingMarkup).toContain('aria-pressed="true"')
})

test('mounted lost unfollow response reconciles both Following and Connections', async () => {
  serverFollowing = [TARGET]
  serverConnections = [TARGET]
  getRequest.mockImplementation(async path => path.includes('/connections') ? page(serverConnections) : path.endsWith('/following') ? page(serverFollowing) : page())
  render(<NetworkHarness />)
  await screen.findByRole('button', { name: `Unfollow User ${TARGET}` })
  deleteRequest.mockImplementationOnce(async () => {
    serverFollowing = []
    serverConnections = []
    throw new Error('response lost after commit')
  })
  fireEvent.click(screen.getByRole('button', { name: `Unfollow User ${TARGET}` }))
  await waitFor(() => expect(screen.getByText('No connections yet.')).not.toBeNull())
  expect(screen.getByText('No following yet.')).not.toBeNull()
})

test('mounted older full Following response cannot overwrite newer mutation reconciliation', async () => {
  let resolveOldFollowing
  const oldFollowing = new Promise(resolve => { resolveOldFollowing = resolve })
  let followingCalls = 0
  getRequest.mockImplementation(async path => {
    if (path.includes('/followers')) return page([TARGET])
    if (!path.endsWith('/following')) return page()
    followingCalls += 1
    if (followingCalls === 1) return page([])
    if (followingCalls === 2) return oldFollowing
    return page([TARGET])
  })
  render(<NetworkHarness />)
  await screen.findByRole('button', { name: `Follow User ${TARGET}` })
  const oldRefresh = loadRemoteNetwork(ACTOR_A, tokenStore.epoch)
  await waitFor(() => expect(followingCalls).toBe(2))
  serverFollowing = [TARGET]
  await act(async () => { await toggleFollowRemote(TARGET, ACTOR_A) })
  expect(getNetwork(ACTOR_A).followedIds).toEqual([TARGET])
  resolveOldFollowing(page([OTHER]))
  await oldRefresh
  expect(getNetwork(ACTOR_A).followedIds).toEqual([TARGET])
})

test('same-actor cross-tab storage event preserves mounted network state', async () => {
  let accessToken = jwtFor(ACTOR_A)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? accessToken : null, setItem() {}, removeItem() {} })
  tokenStore.set(accessToken, null)
  serverFollowing = [TARGET]
  getRequest.mockImplementation(async path => path.includes('/connections') ? page([TARGET]) : path.endsWith('/following') ? page(serverFollowing) : page())
  render(<NetworkHarness />)
  await screen.findByRole('button', { name: `Unfollow User ${TARGET}` })
  accessToken = jwtFor(ACTOR_A)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  expect(screen.getByRole('button', { name: `Unfollow User ${TARGET}` })).not.toBeNull()
  expect(getNetwork(ACTOR_A).followedIds).toContain(TARGET)
})

test('cross-tab actor change clears and fences the previous actor network snapshot', async () => {
  let accessToken = jwtFor(ACTOR_A)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? accessToken : null, setItem() {}, removeItem() {} })
  let releaseActorA
  const actorAResponses = new Promise(resolve => { releaseActorA = resolve })
  let actorARequestCount = 0
  getRequest.mockImplementation(async path => {
    const actorId = JSON.parse(atob(accessToken.split('.')[1])).sub
    if (actorId === ACTOR_A) {
      actorARequestCount += 1
      await actorAResponses
      return path.endsWith('/following') ? page([TARGET]) : page()
    }
    return path.endsWith('/following') ? page([OTHER]) : page()
  })
  render(<NetworkHarness />)
  await waitFor(() => expect(actorARequestCount).toBe(3))
  accessToken = jwtFor(ACTOR_B)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  await screen.findByRole('button', { name: `Unfollow User ${OTHER}` })
  releaseActorA()
  await waitFor(() => expect(screen.queryByRole('button', { name: `Unfollow User ${TARGET}` })).toBeNull())
  expect(getNetwork(ACTOR_A).followedIds).not.toContain(TARGET)
})

test('A to B to A storage switches fence the first delayed A snapshot', async () => {
  let accessToken = jwtFor(ACTOR_A)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? accessToken : null, setItem() {}, removeItem() {} })
  let releaseOldActorA
  const oldActorAResponses = new Promise(resolve => { releaseOldActorA = resolve })
  let actorARequests = 0
  getRequest.mockImplementation(async path => {
    const actorId = JSON.parse(atob(accessToken.split('.')[1])).sub
    if (actorId === ACTOR_A) {
      actorARequests += 1
      if (actorARequests <= 3) {
        await oldActorAResponses
        return path.endsWith('/following') ? page([TARGET]) : page()
      }
      return path.endsWith('/following') ? page([OTHER]) : page()
    }
    return path.endsWith('/following') ? page([OTHER]) : page()
  })
  render(<NetworkHarness />)
  await waitFor(() => expect(actorARequests).toBe(3))
  accessToken = jwtFor(ACTOR_B)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  await screen.findByRole('button', { name: `Unfollow User ${OTHER}` })
  accessToken = jwtFor(ACTOR_A)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  await screen.findByRole('button', { name: `Unfollow User ${OTHER}` })
  releaseOldActorA()
  await waitFor(() => expect(screen.queryByRole('button', { name: `Unfollow User ${TARGET}` })).toBeNull())
  expect(getNetwork(ACTOR_A).followedIds).toEqual([OTHER])
})

test('mounted concurrent mutations keep all targets unknown after newer refresh fails', async () => {
  const pathTarget = `/api/v1/me/following/${TARGET}`
  const pathOther = `/api/v1/me/following/${OTHER}`
  serverFollowing = []
  getRequest.mockImplementation(async path => path.includes('/followers') ? page([TARGET, OTHER]) : path.endsWith('/following') ? page([]) : page())
  render(<NetworkHarness />)
  await screen.findByRole('button', { name: `Follow User ${TARGET}` })
  await screen.findByRole('button', { name: `Follow User ${OTHER}` })
  let releaseOlderRefresh
  const olderRefreshResponse = new Promise(resolve => { releaseOlderRefresh = resolve })
  let followingCalls = 1 // account for the completed mounted page load above
  getRequest.mockImplementation(async path => {
    if (!path.endsWith('/following')) return page()
    followingCalls += 1
    if (followingCalls === 1) return page([])
    if (followingCalls === 2) return olderRefreshResponse
    if (followingCalls === 3) throw new Error('newer reconciliation unavailable')
    return page(serverFollowing)
  })
  putRequest.mockImplementation(async path => {
    serverFollowing = [...new Set([...serverFollowing, path.endsWith(TARGET) ? TARGET : OTHER])]
    return { data: { changed: true, connected: false } }
  })
  fireEvent.click(screen.getByRole('button', { name: `Follow User ${TARGET}` }))
  await waitFor(() => expect(followingCalls).toBe(2))
  fireEvent.click(screen.getByRole('button', { name: `Follow User ${OTHER}` }))
  await waitFor(() => expect(getNetwork(ACTOR_A).unknownFollowIds).toContain(OTHER))
  expect(getNetwork(ACTOR_A).unknownFollowIds).toContain(TARGET)
  releaseOlderRefresh(page([TARGET]))
  await waitFor(() => expect(screen.getAllByRole('button', { name: /Follow status unknown for User/ })).toHaveLength(2))
  expect(getNetwork(ACTOR_A).unknownFollowIds).toEqual(expect.arrayContaining([TARGET, OTHER]))
  expect(putRequest).toHaveBeenCalledWith(pathTarget)
  expect(putRequest).toHaveBeenCalledWith(pathOther)
})

test('stale mounted mutation completion after A to B to A reconciles before changing Connections', async () => {
  let accessToken = jwtFor(ACTOR_A)
  vi.stubGlobal('localStorage', { getItem: key => key === 'access_token' ? accessToken : null, setItem() {}, removeItem() {} })
  serverFollowing = []
  serverConnections = []
  let resolveOldPut
  const oldPutResponse = new Promise(resolve => { resolveOldPut = resolve })
  putRequest.mockImplementationOnce(async () => {
    await oldPutResponse
    return { data: { changed: true, connected: true } }
  })
  render(<NetworkHarness />)
  fireEvent.click(await screen.findByRole('button', { name: `Follow User ${TARGET}` }))
  await waitFor(() => expect(putRequest).toHaveBeenCalledTimes(1))
  const requestsBeforeActorB = getRequest.mock.calls.length
  accessToken = jwtFor(ACTOR_B)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  await waitFor(() => expect(getRequest.mock.calls.length).toBeGreaterThan(requestsBeforeActorB + 2))
  accessToken = jwtFor(ACTOR_A)
  await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: 'access_token', newValue: accessToken })) })
  await screen.findByRole('button', { name: `Follow User ${TARGET}` })
  getRequest.mockImplementationOnce(async path => {
    if (path.endsWith('/following')) throw new Error('current authoritative list unavailable')
    return page(serverConnections)
  })
  resolveOldPut()
  await screen.findByRole('button', { name: `Follow status unknown for User ${TARGET}` })
  expect(getNetwork(ACTOR_A).connectionIds).not.toContain(TARGET)
  expect(screen.getByText('No connections yet.')).not.toBeNull()
  getRequest.mockImplementation(async path => path.includes('/connections') ? page(serverConnections) : path.endsWith('/following') ? page(serverFollowing) : page([TARGET]))
  fireEvent.click(screen.getByRole('button', { name: 'Retry status check' }))
  await screen.findByRole('button', { name: `Follow User ${TARGET}` })
  expect(getNetwork(ACTOR_A).connectionIds).not.toContain(TARGET)
})
