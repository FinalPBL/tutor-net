import { useSyncExternalStore } from 'react'

const emptyPosts = []
const subscribe = () => () => {}
export const getCreatedPosts = () => emptyPosts
export const addSocialPost = () => null
export const useCreatedPosts = () => useSyncExternalStore(subscribe, getCreatedPosts, getCreatedPosts)
