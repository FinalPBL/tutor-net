import { afterEach, describe, expect, test, vi } from 'vitest'

const firebase = vi.hoisted(() => ({
  app: { name: 'tutornet-messaging', options: { apiKey: 'key', authDomain: 'auth', projectId: 'project', appId: 'app' } },
  auth: { currentUser: { uid: '11111111-1111-4111-8111-111111111111' } },
  db: {},
  epoch: 1,
  listeners: new Set(),
  snapshots: [],
  snapshotUnsubscribes: [],
  signOut: vi.fn(async () => {}),
  setDoc: vi.fn(),
  serverTimestamp: vi.fn(() => 'SERVER_TIMESTAMP'),
}))

vi.mock('firebase/app', () => ({
  getApp: vi.fn(() => firebase.app),
  getApps: vi.fn(() => []),
  initializeApp: vi.fn(() => firebase.app),
}))
vi.mock('firebase/auth', () => ({
  connectAuthEmulator: vi.fn(),
  getAuth: vi.fn(() => firebase.auth),
  signInWithCustomToken: vi.fn(async () => {}),
  signOut: firebase.signOut,
}))
vi.mock('firebase/firestore', () => ({
  collection: vi.fn(),
  connectFirestoreEmulator: vi.fn(),
  doc: vi.fn((...parts) => ({ parts })),
  getFirestore: vi.fn(() => firebase.db),
  onSnapshot: vi.fn((target, next) => {
    firebase.snapshots.push({ target, next })
    const unsubscribe = vi.fn()
    firebase.snapshotUnsubscribes.push(unsubscribe)
    return unsubscribe
  }),
  orderBy: vi.fn(),
  query: vi.fn(),
  serverTimestamp: firebase.serverTimestamp,
  setDoc: firebase.setDoc,
}))
vi.mock('@/shared/api', () => ({
  tokenStore: {
    get access() { return 'identity-jwt' },
    get epoch() { return firebase.epoch },
    subscribe: listener => {
      firebase.listeners.add(listener)
      return () => firebase.listeners.delete(listener)
    },
  },
}))
vi.mock('@/entities/conversation/api/messagingApi', () => ({
  getChatToken: vi.fn(async () => 'firebase-custom-token'),
  listConversations: vi.fn(async () => [{
    id: '22222222-2222-4222-8222-222222222222',
    peerUserId: '33333333-3333-4333-8333-333333333333',
  }]),
}))

import { listConversations } from '@/entities/conversation/api/messagingApi'
import { connectMessaging } from '@/entities/conversation/model/firebaseMessaging'

const config = {
  VITE_FIREBASE_API_KEY: 'key',
  VITE_FIREBASE_AUTH_DOMAIN: 'auth',
  VITE_FIREBASE_PROJECT_ID: 'project',
  VITE_FIREBASE_APP_ID: 'app',
  VITE_FIREBASE_LOCAL_EMULATORS: 'false',
}
const callbacks = () => ({ onConversations: vi.fn(), onMessages: vi.fn(), onReadMarker: vi.fn(), onError: vi.fn() })

afterEach(() => {
  vi.clearAllMocks()
  listConversations.mockReset().mockResolvedValue([{
    id: '22222222-2222-4222-8222-222222222222',
    peerUserId: '33333333-3333-4333-8333-333333333333',
  }])
  firebase.epoch = 1
  firebase.listeners.clear()
  firebase.snapshots.length = 0
  firebase.snapshotUnsubscribes.length = 0
  firebase.auth.currentUser = { uid: '11111111-1111-4111-8111-111111111111' }
})

describe('Firebase read markers', () => {
  test('writes one server timestamp to the current Firebase UID marker per conversation', async () => {
    const connection = await connectMessaging(callbacks(), config)

    await connection.markRead('22222222-2222-4222-8222-222222222222')
    await connection.markRead('22222222-2222-4222-8222-222222222222')

    expect(firebase.setDoc).toHaveBeenCalledWith(
      { parts: [firebase.db, 'conversations', '22222222-2222-4222-8222-222222222222', 'reads', '11111111-1111-4111-8111-111111111111'] },
      { lastReadAt: 'SERVER_TIMESTAMP' },
    )
    expect(firebase.serverTimestamp).toHaveBeenCalledOnce()
    expect(firebase.setDoc).toHaveBeenCalledOnce()
  })

  test('does not write markers for invalid conversations or a disposed session', async () => {
    const connection = await connectMessaging(callbacks(), config)

    await connection.markRead('not-a-conversation-id')
    connection.dispose()
    await connection.markRead('22222222-2222-4222-8222-222222222222')

    expect(firebase.setDoc).not.toHaveBeenCalled()
  })

  test('retries a failed marker write without duplicating successful writes', async () => {
    firebase.setDoc.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce()
    const connection = await connectMessaging(callbacks(), config)
    const markRead = () => connection.markRead('22222222-2222-4222-8222-222222222222')

    await expect(markRead()).rejects.toThrow('offline')
    await expect(markRead()).resolves.toBeUndefined()
    await expect(markRead()).resolves.toBeUndefined()

    expect(firebase.setDoc).toHaveBeenCalledTimes(2)
  })

  test('a newly received message allows one later read marker in the same session', async () => {
    const connection = await connectMessaging(callbacks(), config)
    const conversationId = '22222222-2222-4222-8222-222222222222'
    const messageSnapshot = firebase.snapshots[0].next
    const snapshot = (id, sequence) => ({
      docs: [{ id, data: () => ({
        senderId: '33333333-3333-4333-8333-333333333333',
        text: 'New message',
        sentAt: '2026-12-07T04:00:00.000Z',
        sequence,
      }) }],
    })

    await connection.markRead(conversationId)
    messageSnapshot(snapshot('incoming-1', 1))
    await connection.markRead(conversationId)
    await connection.markRead(conversationId)
    messageSnapshot(snapshot('incoming-2', 2))
    await connection.markRead(conversationId)
    await connection.markRead(conversationId)

    expect(firebase.setDoc).toHaveBeenCalledTimes(3)
    expect(firebase.setDoc.mock.calls.map(([, value]) => value)).toEqual([
      { lastReadAt: 'SERVER_TIMESTAMP' },
      { lastReadAt: 'SERVER_TIMESTAMP' },
      { lastReadAt: 'SERVER_TIMESTAMP' },
    ])
  })

  test('replayed snapshots preserve ordered unique messages after reconnect', async () => {
    const events = callbacks()
    await connectMessaging(events, config)
    const messageSnapshot = firebase.snapshots[0].next
    const docs = [
      { id: 'incoming-1', data: () => ({ senderId: '33333333-3333-4333-8333-333333333333', text: 'first', sentAt: '2026-12-07T04:00:00.000Z', sequence: 1 }) },
      { id: 'incoming-2', data: () => ({ senderId: '33333333-3333-4333-8333-333333333333', text: 'second', sentAt: '2026-12-07T04:01:00.000Z', sequence: 2 }) },
    ]
    const replay = { docs }

    messageSnapshot(replay)
    messageSnapshot(replay)

    expect(events.onMessages).toHaveBeenLastCalledWith(
      '22222222-2222-4222-8222-222222222222',
      [
        { id: 'incoming-1', senderId: '33333333-3333-4333-8333-333333333333', text: 'first', sentAt: '2026-12-07T04:00:00.000Z', sequence: 1 },
        { id: 'incoming-2', senderId: '33333333-3333-4333-8333-333333333333', text: 'second', sentAt: '2026-12-07T04:01:00.000Z', sequence: 2 },
      ],
      '11111111-1111-4111-8111-111111111111',
    )
    expect(new Set(events.onMessages.mock.lastCall[1].map(message => message.id)).size).toBe(2)

    firebase.epoch += 1
    firebase.listeners.forEach(listener => listener())
    messageSnapshot(replay)
    expect(events.onMessages).toHaveBeenCalledTimes(2)
  })

  test('does not write after the TutorNET session epoch changes', async () => {
    const connection = await connectMessaging(callbacks(), config)
    firebase.epoch += 1
    firebase.listeners.forEach(listener => listener())

    await connection.markRead('22222222-2222-4222-8222-222222222222')

    expect(firebase.setDoc).not.toHaveBeenCalled()
  })

  test('does not write when Firebase Auth has switched to a different UID', async () => {
    const connection = await connectMessaging(callbacks(), config)
    firebase.auth.currentUser = { uid: '44444444-4444-4444-8444-444444444444' }

    await connection.markRead('22222222-2222-4222-8222-222222222222')

    expect(firebase.setDoc).not.toHaveBeenCalled()
  })

  test('session epoch change unsubscribes snapshots and signs out Firebase Auth', async () => {
    const connection = await connectMessaging(callbacks(), config)
    firebase.epoch += 1
    firebase.listeners.forEach(listener => listener())

    expect(firebase.snapshotUnsubscribes).toHaveLength(2)
    expect(firebase.snapshotUnsubscribes.every(unsubscribe => unsubscribe.mock.calls.length === 1)).toBe(true)
    expect(firebase.signOut).toHaveBeenCalledWith(firebase.auth)
    connection.dispose()
    expect(firebase.signOut).toHaveBeenCalledOnce()
  })

  test('session change aborts conversation pagination before Firebase listeners start', async () => {
    let requestSignal
    listConversations.mockImplementation(({ signal }) => {
      requestSignal = signal
      return new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(new Error('aborted'))))
    })
    const pending = connectMessaging(callbacks(), config).catch(error => error)
    await Promise.resolve()
    firebase.epoch += 1
    firebase.listeners.forEach(listener => listener())

    await pending

    expect(requestSignal.aborted).toBe(true)
    expect(firebase.snapshots).toHaveLength(0)
    expect(firebase.signOut).toHaveBeenCalledWith(firebase.auth)
  })
})
