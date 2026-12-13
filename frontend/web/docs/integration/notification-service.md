# Notification Service (Web Push)

The web client uses the authenticated Notification API through the shared API client.
Inbox reads remain authoritative; an FCM message only triggers a refresh.

## Browser device lifecycle

- Push is optional and disabled until the signed-in user chooses **Enable** on the
  Notifications page. Permission is never requested on app startup.
- Device registration sends `{ token, platform: "WEB" }` to
  `POST /api/v1/notifications/devices` and uses the returned `{ id }` for owner-scoped
  deletion and per-device presence.
- The client keeps only the device ID and a SHA-256 token fingerprint in local storage;
  the FCM token remains with Firebase Messaging. Bearer tokens are never persisted for
  cleanup. A failed deletion is retained as an owner-scoped pending cleanup and retried
  after that owner signs in again.
- Foreground and service-worker messages refresh `GET /api/v1/notifications` and
  `GET /api/v1/notifications/unread-count`; payload text is not used to mutate the inbox.
- While a signed-in device is actively viewing a conversation, that tab sends presence
  for its own random session UUID and registered device every 30 seconds. It clears
  presence on navigation, hidden-tab state, or session change. Other devices remain
  independently eligible for push.

## Firebase configuration

Set these public Firebase Web app values and the public Web Push VAPID key in the
deployment environment. Do not commit private credentials or invent placeholder values:

```dotenv
VITE_FIREBASE_API_KEY=
VITE_FIREBASE_AUTH_DOMAIN=
VITE_FIREBASE_PROJECT_ID=
VITE_FIREBASE_APP_ID=
VITE_FIREBASE_MESSAGING_SENDER_ID=
VITE_FIREBASE_VAPID_KEY=
```

The Vite build emits a root-scoped `firebase-messaging-sw.js`; local development serves
the module worker with `Service-Worker-Allowed: /`. Browser permission, secure-context,
project configuration, service-worker registration, and real provider delivery require
deployment-specific browser acceptance.
