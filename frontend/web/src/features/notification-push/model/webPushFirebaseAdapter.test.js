import { describe, expect, it } from 'vitest'
import { readWebPushConfig } from './webPushFirebaseAdapter'

describe('Web Push Firebase deployment config', () => {
  it('stays disabled until every Firebase Web and public VAPID field is supplied', () => {
    expect(readWebPushConfig({})).toBeNull()
    expect(readWebPushConfig({
      VITE_FIREBASE_API_KEY: 'api-key',
      VITE_FIREBASE_AUTH_DOMAIN: 'project.firebaseapp.com',
      VITE_FIREBASE_PROJECT_ID: 'project',
      VITE_FIREBASE_APP_ID: 'app-id',
      VITE_FIREBASE_MESSAGING_SENDER_ID: 'sender-id',
      VITE_FIREBASE_VAPID_KEY: 'public-vapid-key',
    })).toMatchObject({ messagingSenderId: 'sender-id', vapidKey: 'public-vapid-key' })
  })
})
