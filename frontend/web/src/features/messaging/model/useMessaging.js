import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { tokenStore } from '@/shared/api'
import {
  getConversations,
  markConversationRead,
  replaceConversations,
  replaceConversationMessages,
  resetConversations,
  updateConversationReadMarker,
  useConversations,
} from '@/entities/conversation'
import { messagingErrorMessage } from '@/entities/conversation/api/messagingApi'
import { connectMessaging, readFirebaseConfig } from '@/entities/conversation/model/firebaseMessaging'

export function useMessaging() {
  const access = useSyncExternalStore(tokenStore.subscribe, () => tokenStore.access, () => null)
  useConversations()
  const connection = useRef(null)
  const initialStatus = !readFirebaseConfig() || !access ? 'unavailable' : 'loading'
  const [status, setStatus] = useState(initialStatus)
  const [error, setError] = useState(() => !readFirebaseConfig()
    ? messagingErrorMessage({ code: 'FIREBASE_CONFIG_UNAVAILABLE' })
    : !access ? messagingErrorMessage({ code: 'UNAUTHORIZED' }) : '')
  const [uid, setUid] = useState(null)

  useEffect(() => {
    resetConversations()
    const config = readFirebaseConfig()
    if (!config) {
      return undefined
    }
    if (!access) {
      return undefined
    }

    let active = true
    connectMessaging({
      onConversations: replaceConversations,
      onMessages: replaceConversationMessages,
      onReadMarker: updateConversationReadMarker,
      onError: cause => {
        if (!active) return
        setStatus('unavailable')
        setError(messagingErrorMessage(cause))
      },
    }, import.meta.env).then(value => {
      if (!active) {
        value.dispose()
        return
      }
      connection.current = value
      setUid(value.uid)
      setStatus('ready')
    }).catch(cause => {
      if (!active) return
      setStatus('unavailable')
      setError(messagingErrorMessage(cause))
    })

    return () => {
      active = false
      connection.current?.dispose()
      connection.current = null
      resetConversations()
      setUid(null)
    }
  }, [access])

  const markRead = conversationId => {
    markConversationRead(conversationId)
    connection.current?.markRead(conversationId).catch(cause => {
      setError(messagingErrorMessage(cause))
    })
  }
  const send = input => {
    if (!connection.current) {
      return Promise.reject(Object.assign(new Error('A signed-in TutorNET session is required.'), { code: 'UNAUTHORIZED' }))
    }
    return connection.current.sendMessage(input)
  }

  return { conversations: getConversations(), status, error, uid, markRead, send }
}
