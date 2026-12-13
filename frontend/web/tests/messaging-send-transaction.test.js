import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'

const firebase = vi.hoisted(() => ({
  app: { name: 'tutornet-messaging', options: { apiKey: 'key', authDomain: 'auth', projectId: 'project', appId: 'app' } },
  auth: { currentUser: null }, db: {}, epoch: 1, listeners: new Set(), existingMessage: null,
  room: { members: ['11111111-1111-4111-8111-111111111111', '33333333-3333-4333-8333-333333333333'], conversationSequence: 7, lastMessageId: null },
  transactionGets: [], transactionSets: [], transactionUpdates: [], runTransaction: vi.fn(), orderBy: vi.fn(),
  signOut: vi.fn(async () => { firebase.auth.currentUser = null }),
}))

vi.mock('firebase/app', () => ({ getApp: vi.fn(() => firebase.app), getApps: vi.fn(() => []), initializeApp: vi.fn(() => firebase.app) }))
vi.mock('firebase/auth', () => ({
  connectAuthEmulator: vi.fn(), getAuth: vi.fn(() => firebase.auth),
  signInWithCustomToken: vi.fn(async (_auth, token) => { firebase.auth.currentUser = { uid: token.slice('firebase-'.length) } }),
  signOut: firebase.signOut,
}))
vi.mock('firebase/firestore', () => ({
  collection: vi.fn((...parts) => ({ kind: 'collection', parts })), connectFirestoreEmulator: vi.fn(),
  doc: vi.fn((...parts) => ({ kind: 'doc', parts })), getFirestore: vi.fn(() => firebase.db), onSnapshot: vi.fn(() => () => {}),
  orderBy: firebase.orderBy, query: vi.fn(), runTransaction: firebase.runTransaction, serverTimestamp: vi.fn(() => 'SERVER_TIMESTAMP'), setDoc: vi.fn(),
}))
vi.mock('@/shared/api', () => ({ tokenStore: {
  get access() { return 'identity-jwt' }, get epoch() { return firebase.epoch },
  subscribe: listener => { firebase.listeners.add(listener); return () => firebase.listeners.delete(listener) },
} }))
vi.mock('@/entities/conversation/api/messagingApi', () => ({
  getChatToken: vi.fn(async () => 'firebase-11111111-1111-4111-8111-111111111111'),
  listConversations: vi.fn(async () => [{ id: '22222222-2222-4222-8222-222222222222', peerUserId: '33333333-3333-4333-8333-333333333333' }]),
}))

import { connectMessaging } from '@/entities/conversation/model/firebaseMessaging'

const UID = '11111111-1111-4111-8111-111111111111'
const CONVERSATION_ID = '22222222-2222-4222-8222-222222222222'
const MESSAGE_ID = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'
const config = { VITE_FIREBASE_API_KEY: 'key', VITE_FIREBASE_AUTH_DOMAIN: 'auth', VITE_FIREBASE_PROJECT_ID: 'project', VITE_FIREBASE_APP_ID: 'app', VITE_FIREBASE_LOCAL_EMULATORS: 'false' }
const callbacks = () => ({ onConversations: vi.fn(), onMessages: vi.fn(), onReadMarker: vi.fn(), onError: vi.fn() })

beforeEach(() => {
  firebase.epoch = 1; firebase.auth.currentUser = null; firebase.existingMessage = null
  firebase.room = { members: [UID, '33333333-3333-4333-8333-333333333333'], conversationSequence: 7, lastMessageId: null }
  firebase.transactionGets.length = 0; firebase.transactionSets.length = 0; firebase.transactionUpdates.length = 0; firebase.orderBy.mockClear()
  let transactionQueue = Promise.resolve()
  firebase.runTransaction.mockImplementation((_db, callback) => {
    const run = transactionQueue.then(async () => callback({
      get: async ref => {
        firebase.transactionGets.push(ref)
        return {
          exists: () => ref.parts.at(-2) === 'messages' ? Boolean(firebase.existingMessage) : true,
          data: () => ref.parts.at(-2) === 'messages' ? firebase.existingMessage : firebase.room,
        }
      },
      set: (...args) => firebase.transactionSets.push(args),
      update: (...args) => {
        firebase.transactionUpdates.push(args)
        firebase.room = { ...firebase.room, ...args[1] }
      },
    }))
    transactionQueue = run.catch(() => {})
    return run
  })
})
afterEach(() => { firebase.listeners.clear(); vi.clearAllMocks() })

describe('Firebase message transaction', () => {
  test('atomically advances the room and creates the exact sequenced message', async () => {
    const connection = await connectMessaging(callbacks(), config)
    expect(firebase.orderBy).toHaveBeenCalledWith('sequence', 'asc')
    await connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: MESSAGE_ID, text: 'hello' })
    expect(firebase.transactionGets[0].parts.at(-2)).toBe('messages')
    expect(firebase.transactionUpdates[0][1]).toEqual({ conversationSequence: 8, lastMessageId: MESSAGE_ID })
    expect(firebase.transactionSets[0][1]).toEqual({ senderId: UID, text: 'hello', sentAt: 'SERVER_TIMESTAMP', sequence: 8 })
  })
  test('concurrent sends commit unique monotonic room sequences', async () => {
    const connection = await connectMessaging(callbacks(), config)
    await Promise.all([
      connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: MESSAGE_ID, text: 'first' }),
      connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', text: 'second' }),
    ])
    expect(firebase.transactionUpdates.map(([, update]) => update.conversationSequence)).toEqual([8, 9])
    expect(firebase.transactionSets.map(([, message]) => message.sequence)).toEqual([8, 9])
  })
  test('same sender and text is an idempotent retry', async () => {
    firebase.existingMessage = { senderId: UID, text: 'hello', sentAt: 'old', sequence: 8 }
    const connection = await connectMessaging(callbacks(), config)
    await expect(connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: MESSAGE_ID, text: 'hello' })).resolves.toMatchObject({ created: false, messageId: MESSAGE_ID })
    expect(firebase.transactionSets).toHaveLength(0); expect(firebase.transactionUpdates).toHaveLength(0)
  })
  test('different content for an existing ID is a conflict', async () => {
    firebase.existingMessage = { senderId: UID, text: 'different', sentAt: 'old', sequence: 8 }
    const connection = await connectMessaging(callbacks(), config)
    await expect(connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: MESSAGE_ID, text: 'hello' })).rejects.toMatchObject({ code: 'CONFLICT' })
  })
  test('session epoch change fences the transaction', async () => {
    const connection = await connectMessaging(callbacks(), config); firebase.epoch += 1
    firebase.listeners.forEach(listener => listener())
    await expect(connection.sendMessage({ conversationId: CONVERSATION_ID, messageId: MESSAGE_ID, text: 'hello' })).rejects.toMatchObject({ code: 'UNAUTHORIZED' })
    expect(firebase.runTransaction).not.toHaveBeenCalled()
  })
})
