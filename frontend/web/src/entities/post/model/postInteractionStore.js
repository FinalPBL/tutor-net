import { useCallback, useSyncExternalStore } from 'react'

const savedPostIds = new Set()
const likedPostIds = new Set()
const listeners = new Set()

function notify() {
  listeners.forEach(listener => listener())
}

function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

function toggle(set, postId) {
  if (!postId) return false
  if (set.has(postId)) set.delete(postId)
  else set.add(postId)
  notify()
  return set.has(postId)
}

function usePostInteraction(postId, set) {
  const getSnapshot = useCallback(() => Boolean(postId && set.has(postId)), [postId, set])
  const active = useSyncExternalStore(subscribe, getSnapshot, getSnapshot)
  const toggleActive = useCallback(() => toggle(set, postId), [postId, set])
  return [active, toggleActive]
}

export const usePostSaved = postId => usePostInteraction(postId, savedPostIds)
export const usePostLiked = postId => usePostInteraction(postId, likedPostIds)
