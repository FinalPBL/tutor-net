import { useLayoutEffect } from 'react'
import { restorePageScroll, savePageScroll } from '@/shared/model/pageScroll'

export function usePageScrollRestoration(key) {
  useLayoutEffect(() => {
    const previous = window.history.scrollRestoration
    window.history.scrollRestoration = 'manual'
    restorePageScroll(key)
    const save = () => savePageScroll(key)
    window.addEventListener('scroll', save, { passive: true })
    return () => {
      save()
      window.removeEventListener('scroll', save)
      window.history.scrollRestoration = previous
    }
  }, [key])
}
