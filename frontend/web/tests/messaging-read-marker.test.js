import { afterEach, describe, expect, test, vi } from 'vitest'

const firebase = vi.hoisted(() => ({
  app: { name: 'tutornet-messaging', options: { apiKey: 'key', authDomain: 'auth', projectId: 'project', appId: 'app' } },
  auth: { currentUser: { uid: '11111111-1111-4111-8111-111111111111' } },
  db: {},
  reads: [],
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
  signOut: vi.fn(async () => {}),
}))
vi.mock('firebase/firestore', () => ({
  collection: vi.fn(),
  connectFirestoreEmulator: vi.fn(),
  doc: vi.fn((...parts) => ({ parts })),
  getFirestore: vi.fn(() => firebase.db),
  onSnapshot: vi.fn((target, next) => {
    firebase.reads.push(target)
    next({ exists: () => false, data: () => undefined, docs: [] })
    return vi.fn()
  }),
  orderBy: vi.fn(),
  query: vi.fn(),
  serverTimestamp: firebase.serverTimestamp,
  setDoc: firebase.setDoc,
}))
vi.mock('@/shared/api', () => ({
  tokenStore: {
    access: 'identity-jwt',
    epoch: 1,
    subscribe: () => () => {},
  },
}))
vi.mock('@/entities/conversation/api/messagingApi', () => ({
  getChatToken: vi.fn(async () => 'firebase-custom-token'),
  listConversations: vi.fn(async () => [{
    id: '22222222-2222-4222-8222-222222222222',
    peerUserId: '33333333-3333-4333-8333-333333333333',
  }]),
}))

import { connectMessaging } from '@/entities/conversation/model/firebaseMessaging'

afterEach(() => {
  vi.clearAllMocks()
  firebase.reads.length = 0
})

describe('Firebase read markers', () => {
  test('writes only the authenticated member marker with serverTimestamp', async () => {
    const connection = await connectMessaging({
      onConversations: vi.fn(),
      onMessages: vi.fn(),
      onReadMarker: vi.fn(),
      onError: vi.fn(),
    }, {
      VITE_FIREBASE_API_KEY: 'key',
      VITE_FIREBASE_AUTH_DOMAIN: 'auth',
      VITE_FIREBASE_PROJECT_ID: 'project',
      VITE_FIREBASE_APP_ID: 'app',
      VITE_FIREBASE_LOCAL_EMULATORS: 'false',
    })

    await connection.markRead('22222222-2222-4222-8222-222222222222')
    await connection.markRead('22222222-2222-4222-8222-222222222222')

    expect(firebase.setDoc).toHaveBeenCalledWith(
      { parts: [firebase.db, 'conversations', '22222222-2222-4222-8222-222222222222', 'reads', '11111111-1111-4111-8111-111111111111'] },
      { lastReadAt: 'SERVER_TIMESTAMP' },
    )
    expect(firebase.serverTimestamp).toHaveBeenCalledOnce()
    expect(firebase.setDoc).toHaveBeenCalledOnce()
  })
})
