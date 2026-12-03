import { useLayoutEffect } from 'react'
import { restorePageScroll, savePageScroll } from '@/shared/model/pageScroll'

// The optional document supports embedded views; normal routes use their own document.
export function usePageScrollRestoration(key, ownerDocument) {
  useLayoutEffect(() => {
    const doc = ownerDocument ?? document
    const win = doc.defaultView
    const layout = doc.querySelector('.home-layout')
    const main = layout?.querySelector('main')
    const previous = win.history.scrollRestoration
    // DOM history belongs to the embedding window, not React state.
    // eslint-disable-next-line react-hooks/immutability
    win.history.scrollRestoration = 'manual'
    let position = 0
    restorePageScroll(key, options => { position = options.top })
    const scrollOwner = () => main && win.innerWidth >= 1024 && layout.dataset.scrollMode === 'feed' ? main : win
    const restore = () => scrollOwner().scrollTo({ top: position, left: 0, behavior: 'instant' })
    const save = event => {
      if (event.currentTarget !== scrollOwner()) return
      position = event.currentTarget === win ? win.scrollY : main.scrollTop
      savePageScroll(key, position)
    }
    const observer = new win.MutationObserver(restore)
    if (layout) observer.observe(layout, { attributes: true, attributeFilter: ['data-scroll-mode'] })
    restore()
    const frame = win.requestAnimationFrame(restore)
    win.addEventListener('scroll', save, { passive: true })
    main?.addEventListener('scroll', save, { passive: true })
    win.addEventListener('resize', restore)
    return () => {
      savePageScroll(key, position)
      win.cancelAnimationFrame(frame)
      observer.disconnect()
      win.removeEventListener('scroll', save)
      main?.removeEventListener('scroll', save)
      win.removeEventListener('resize', restore)
      win.history.scrollRestoration = previous
    }
  }, [key, ownerDocument])
}
