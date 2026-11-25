// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useEffect, useRef, useState } from 'react'

const FADE_TOKENS = Object.freeze({
  edge: 'h-6',
  top: 'bg-gradient-to-b from-[var(--scroll-fade-background)] to-transparent',
  bottom: 'bg-gradient-to-t from-[var(--scroll-fade-background)] to-transparent',
})

export function ScrollFade({ children, className = '', scrollClassName = '', testId = 'scroll-fade-area' }) {
  const scrollRef = useRef(null)
  const [edges, setEdges] = useState({ top: false, bottom: false })
  useEffect(() => {
    const element = scrollRef.current
    if (!element) return undefined
    const update = () => setEdges({
      top: element.scrollTop > 0,
      bottom: element.scrollTop + element.clientHeight < element.scrollHeight,
    })
    update()
    element.addEventListener('scroll', update, { passive: true })
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(update)
    observer?.observe(element)
    if (element.firstElementChild) observer?.observe(element.firstElementChild)
    return () => {
      element.removeEventListener('scroll', update)
      observer?.disconnect()
    }
  }, [])

  return <div className={`relative min-h-0 ${className}`}>
    {edges.top && <div data-scroll-fade="top" aria-hidden="true" className={`pointer-events-none absolute inset-x-0 top-0 z-10 ${FADE_TOKENS.edge} ${FADE_TOKENS.top}`} />}
    <div data-testid={testId} ref={scrollRef} className={`min-h-0 overflow-y-auto ${scrollClassName}`}>{children}</div>
    {edges.bottom && <div data-scroll-fade="bottom" aria-hidden="true" className={`pointer-events-none absolute inset-x-0 bottom-0 z-10 ${FADE_TOKENS.edge} ${FADE_TOKENS.bottom}`} />}
  </div>
}
