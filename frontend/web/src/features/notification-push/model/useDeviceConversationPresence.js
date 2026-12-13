import { useEffect, useRef } from 'react'
import { createDevicePresence } from './devicePresence'

export function useDeviceConversationPresence(deviceId, conversationId) {
  const presence = useRef(null)
  if (presence.current == null) presence.current = createDevicePresence()
  useEffect(() => {
    if (!deviceId || !conversationId) return undefined
    return presence.current.start(deviceId, conversationId)
  }, [deviceId, conversationId])
}
