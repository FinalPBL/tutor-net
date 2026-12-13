import { useEffect, useSyncExternalStore } from 'react'
import { refreshNotificationInbox } from '@/entities/notification'
import { registerNotificationDevice, removeNotificationDevice } from '@/entities/notification/api/notificationApi'
import { getTokenSubject } from '@/entities/profile/model/profileQueries'
import { tokenStore } from '@/shared/api'
import { createWebPushLifecycle } from './webPushLifecycle'
import { createFirebaseWebPushAdapter, readWebPushConfig } from './webPushFirebaseAdapter'

const firebase = createFirebaseWebPushAdapter()
export const webPushLifecycle = createWebPushLifecycle({
  session: tokenStore,
  actorForAccess: getTokenSubject,
  readConfig: readWebPushConfig,
  firebase,
  api: {
    registerDevice: registerNotificationDevice,
    removeDevice: removeNotificationDevice,
  },
  inbox: { refresh: refreshNotificationInbox },
})

export function WebPushStartup() {
  useEffect(() => webPushLifecycle.start(), [])
  return null
}

export function useWebPushState() {
  return useSyncExternalStore(webPushLifecycle.subscribe, webPushLifecycle.getSnapshot, webPushLifecycle.getSnapshot)
}
