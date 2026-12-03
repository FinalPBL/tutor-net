// Firebase chat session lifecycle (SDK calls stubbed; the app code under test is real).
import { beforeEach, describe, expect, test, vi } from 'vitest'

const calls = vi.hoisted(() => ({ init: 0, signIn: [], signOut: 0, deleteApp: 0, unsubscribe: 0, writes: 0, uid: null }))
vi.mock('@/shared/config/firebaseConfig', () => ({ firebaseConfig: { options: { apiKey: 'k', projectId: 'tutornet-dev' }, emulators: { firestore: null, auth: null } }, isChatConfigured: () => true }))
vi.mock('@/entities/chat/api/chatApi', () => ({ getChatToken: vi.fn(async () => ({ token: 'custom-token' })) }))
vi.mock('firebase/app', () => ({ initializeApp: () => { calls.init++; return {} }, deleteApp: async () => { calls.deleteApp++ } }))
vi.mock('firebase/auth', () => ({
  initializeAuth: () => ({}), inMemoryPersistence: 'memory', connectAuthEmulator: () => {},
  signInWithCustomToken: async (_auth, token) => { calls.signIn.push(token); return { user: { uid: calls.uid } } },
  signOut: async () => { calls.signOut++ },
}))
vi.mock('firebase/firestore', () => {
  const write = () => { calls.writes++ }
  return {
    getFirestore: () => ({}), connectFirestoreEmulator: () => {}, collection: () => ({}), query: () => ({}), orderBy: () => ({}), limitToLast: () => ({}), where: () => ({}),
    onSnapshot: (_q, next) => { next({ docs: [{ id: 'm1', data: () => ({ senderId: 'u1', text: 'Hi', sentAt: { toMillis: () => 5 } }) }] }); return () => { calls.unsubscribe++ } },
    setDoc: write, addDoc: write, updateDoc: write, deleteDoc: write,
  }
})

const { connectChat, disconnectChat, subscribeMessages } = await import('@/entities/chat/model/chatFirebase')
const flush = () => new Promise(resolve => setTimeout(resolve, 0))

describe('chat Firebase session', () => {
  beforeEach(async () => { disconnectChat(); await flush(); Object.assign(calls, { init: 0, signIn: [], signOut: 0, deleteApp: 0, unsubscribe: 0, writes: 0, uid: 'u1' }) })

  test('signs in once with the chat token and reads messages (no Firestore writes)', async () => {
    const seen = []
    subscribeMessages('u1', 'c1', messages => seen.push(messages))
    await connectChat('u1'); await flush()
    expect(calls.signIn).toEqual(['custom-token'])
    expect(seen[0]).toEqual([{ id: 'm1', senderId: 'u1', text: 'Hi', sentAt: 5, pending: false }])
    expect(calls.writes).toBe(0)
  })
  test('logout stops listeners, signs out and drops the app', async () => {
    subscribeMessages('u1', 'c1', () => {}); subscribeMessages('u1', 'c2', () => {})
    await connectChat('u1'); await flush()
    disconnectChat(); await flush()
    expect([calls.unsubscribe, calls.signOut, calls.deleteApp]).toEqual([2, 1, 1])
  })
  test('another account closes the previous session first', async () => {
    await connectChat('u1'); subscribeMessages('u1', 'c1', () => {}); await flush()
    calls.uid = 'u2'
    await connectChat('u2'); await flush()
    expect(calls.unsubscribe).toBe(1)
    expect(calls.signOut).toBe(1)
    expect(calls.init).toBe(2)
  })
  test('a token for another user is refused', async () => {
    calls.uid = 'someone-else'
    await expect(connectChat('u1')).rejects.toThrow(/another user/)
  })
})
