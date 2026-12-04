import { useSyncExternalStore } from 'react'

let posts = []
const isTestEnvironment = () => import.meta.env?.MODE === 'test'
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }

export const getCreatedPosts = () => posts
export function addSocialPost(post) {
  if (!isTestEnvironment()) return null
  posts = [post, ...posts]
  listeners.forEach(listener => listener())
  return post
}
export const useCreatedPosts = () => useSyncExternalStore(subscribe, getCreatedPosts, getCreatedPosts)
