// eslint-disable-next-line no-unused-vars
import React, { useEffect, useRef, useState } from 'react'
import './pageLayout.css'

export function PageContainer({ children, columns = 'single', className = '', ...props }) {
  return <div data-page-columns={columns} className={`page-container mx-auto grid w-full min-w-0 items-start gap-3 px-4 py-4 md:gap-4 md:py-6 sm:px-6 ${className}`} {...props}>{children}</div>
}

// Oversized panels return to document flow so every section remains reachable.
export function Sidebar({ children, className = '', panel = false, onOverflowChange, ...props }) {
  const ref = useRef(null)
  const contentRef = useRef(null)
  const [fits, setFits] = useState(false)
  useEffect(() => {
    const node = ref.current
    const win = node.ownerDocument.defaultView
    const measure = () => {
      const available = panel
        ? win.innerHeight - (parseFloat(win.getComputedStyle(node).getPropertyValue('--home-navbar-height')) || 0) - 48
        : win.innerHeight - 112
      const height = panel ? contentRef.current.scrollHeight : node.getBoundingClientRect().height
      const nextFits = height <= available + 1
      setFits(nextFits)
      onOverflowChange?.(!nextFits)
    }
    measure()
    const observer = new win.ResizeObserver(measure)
    observer.observe(panel ? contentRef.current : node)
    const mutations = new win.MutationObserver(measure)
    if (panel) mutations.observe(contentRef.current, { childList: true, subtree: true, characterData: true })
    win.addEventListener('resize', measure)
    return () => { observer.disconnect(); mutations.disconnect(); win.removeEventListener('resize', measure) }
  }, [panel, onOverflowChange])
  return <aside ref={ref} data-sticky={fits} data-panel={panel || undefined} data-overflow={panel ? !fits : undefined} className={`page-sidebar min-w-0 self-start ${panel ? 'sidebar-panel' : 'space-y-4'} ${className}`} {...props}>
    {panel ? <div ref={contentRef} className="sidebar-panel-content">{children}</div> : children}
  </aside>
}
