import { useSyncExternalStore } from 'react'

let posts = []
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }

export const getCreatedPosts = () => posts
export function addSocialPost(post) {
  posts = [post, ...posts]
  listeners.forEach(listener => listener())
  return post
}
export const useCreatedPosts = () => useSyncExternalStore(subscribe, getCreatedPosts, getCreatedPosts)
