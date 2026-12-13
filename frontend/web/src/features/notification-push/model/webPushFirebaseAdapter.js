const APP_NAME = 'tutornet-web-push'

async function messagingFor(config) {
  const [{ getApps, initializeApp }, { getMessaging }] = await Promise.all([
    import('firebase/app'),
    import('firebase/messaging'),
  ])
  const existing = getApps().find(app => app.name === APP_NAME)
  if (existing) {
    if (Object.entries(config).some(([key, value]) => existing.options[key] !== value)) {
      throw new Error('The configured Firebase project changed while Web Push was active.')
    }
    return getMessaging(existing)
  }
  return getMessaging(initializeApp(config, APP_NAME))
}

export function readWebPushConfig(env = import.meta.env) {
  const config = {
    apiKey: env?.VITE_FIREBASE_API_KEY?.trim(),
    authDomain: env?.VITE_FIREBASE_AUTH_DOMAIN?.trim(),
    projectId: env?.VITE_FIREBASE_PROJECT_ID?.trim(),
    appId: env?.VITE_FIREBASE_APP_ID?.trim(),
    messagingSenderId: env?.VITE_FIREBASE_MESSAGING_SENDER_ID?.trim(),
    vapidKey: env?.VITE_FIREBASE_VAPID_KEY?.trim(),
  }
  return Object.values(config).every(Boolean) ? config : null
}

export function createFirebaseWebPushAdapter({ env = import.meta.env, navigatorRef = globalThis.navigator } = {}) {
  function config() {
    const value = readWebPushConfig(env)
    if (!value) throw new Error('Web Push is not configured for this deployment.')
    const { vapidKey, ...firebaseConfig } = value
    return { vapidKey, firebaseConfig }
  }

  return {
    async supported() {
      const { isSupported } = await import('firebase/messaging')
      return isSupported()
    },
    async registerWorker() {
      if (!navigatorRef?.serviceWorker) throw new Error('This browser does not provide service workers.')
      const url = import.meta.env?.DEV ? '/src/firebase-messaging-sw.js' : '/firebase-messaging-sw.js'
      return navigatorRef.serviceWorker.register(url, { scope: '/', type: 'module' })
    },
    async getToken(vapidKey, serviceWorkerRegistration) {
      const { firebaseConfig } = config()
      const { getToken } = await import('firebase/messaging')
      return getToken(await messagingFor(firebaseConfig), { vapidKey, serviceWorkerRegistration })
    },
    async deleteToken() {
      const value = readWebPushConfig(env)
      if (!value) return false
      const firebaseConfig = { ...value }
      delete firebaseConfig.vapidKey
      const { deleteToken } = await import('firebase/messaging')
      return deleteToken(await messagingFor(firebaseConfig))
    },
    async listen(listener) {
      const { firebaseConfig } = config()
      const { onMessage } = await import('firebase/messaging')
      return onMessage(await messagingFor(firebaseConfig), listener)
    },
  }
}
