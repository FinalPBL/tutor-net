import { describe, expect, test } from 'vitest'
import { isMessagingDemoEnabled } from '@/entities/conversation'
import { readFirebaseEmulatorConfig } from '@/entities/conversation/model/firebaseMessaging'

describe('messaging mode boundary', () => {
  test('never enables a runtime demo mode', () => {
    expect(isMessagingDemoEnabled({ DEV: true })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: true, VITE_MESSAGING_MODE: 'real' })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: false, VITE_MESSAGING_MODE: 'demo' })).toBe(false)
    expect(isMessagingDemoEnabled({ DEV: true, VITE_MESSAGING_MODE: 'demo' })).toBe(false)
  })

  test('local Firebase emulators require explicit loopback hosts', () => {
    expect(readFirebaseEmulatorConfig({ VITE_FIREBASE_LOCAL_EMULATORS: 'true', VITE_FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9099', VITE_FIRESTORE_EMULATOR_HOST: '127.0.0.1:8085' })).toEqual({ authHost: '127.0.0.1', authPort: 9099, firestoreHost: '127.0.0.1', firestorePort: 8085 })
    expect(readFirebaseEmulatorConfig({ VITE_FIREBASE_LOCAL_EMULATORS: 'false', VITE_FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9099', VITE_FIRESTORE_EMULATOR_HOST: '127.0.0.1:8085' })).toBeNull()
    expect(readFirebaseEmulatorConfig({ PROD: true, VITE_FIREBASE_LOCAL_EMULATORS: 'true', VITE_FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9099', VITE_FIRESTORE_EMULATOR_HOST: '127.0.0.1:8085' })).toBeNull()
    expect(() => readFirebaseEmulatorConfig({ VITE_FIREBASE_LOCAL_EMULATORS: 'true', VITE_FIREBASE_AUTH_EMULATOR_HOST: 'cloud.example:9099', VITE_FIRESTORE_EMULATOR_HOST: '127.0.0.1:8085' })).toThrow('FIREBASE_EMULATOR_HOST_NOT_LOOPBACK')
  })
})
