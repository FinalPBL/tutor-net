import { initializeApp } from 'firebase/app'
import { getMessaging, onBackgroundMessage } from 'firebase/messaging/sw'

const config = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
}

if (Object.values(config).every(Boolean)) {
  const messaging = getMessaging(initializeApp(config, 'tutornet-web-push'))
  onBackgroundMessage(messaging, payload => {
    void self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(clients => {
      clients.forEach(client => client.postMessage({ type: 'TUTORNET_NOTIFICATION' }))
    })
    const title = payload.notification?.title || 'TutorNET'
    const options = {
      body: payload.notification?.body || 'You have a new notification.',
      data: { route: '/notifications' },
      tag: payload.data?.notificationId || undefined,
    }
    return self.registration.showNotification(title, options)
  })
}

self.addEventListener('notificationclick', event => {
  event.notification.close()
  const route = new URL('/notifications', self.location.origin).href
  event.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(async clients => {
    for (const client of clients) {
      if ('focus' in client) {
        try {
          await client.navigate(route)
          return client.focus()
        } catch { /* Open a fresh app page below if this client cannot navigate. */ }
      }
    }
    return self.clients.openWindow(route)
  }))
})
