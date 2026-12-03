// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React, { useLayoutEffect, useRef, useState } from 'react'
import { PageContainer, Sidebar } from '@/shared/ui'

// A missing sidebar never reserves an empty column; oversized rails use document scrolling.
export function HomeLayout({ header, left, center, right, mobileLeft = null, centerHeader = null, rightHeader = null, variant = 'page' }) {
  const ref = useRef(null)
  const [headerHeight, setHeaderHeight] = useState(64)
  const [leftOverflow, setLeftOverflow] = useState(false)
  const [rightOverflow, setRightOverflow] = useState(false)
  useLayoutEffect(() => {
    const node = ref.current
    const win = node.ownerDocument.defaultView
    const headerNode = node.querySelector(':scope > :not(.page-container)')
    const measure = () => setHeaderHeight(headerNode?.getBoundingClientRect().height ?? 0)
    measure()
    const observer = new win.ResizeObserver(measure)
    if (headerNode) observer.observe(headerNode)
    return () => observer.disconnect()
  }, [header])
  const hasRight = Boolean(right || rightHeader)
  const columns = left ? (hasRight ? 'both' : 'left') : (hasRight ? 'right' : 'single')
  return <div ref={ref} style={{ '--home-navbar-height': `${headerHeight}px`, '--sidebar-available-height': `calc(100dvh - ${headerHeight}px - 3rem)` }} data-scroll-mode={(left && leftOverflow) || (hasRight && rightOverflow) ? 'document' : 'feed'} data-layout-variant={variant} className="home-layout min-h-screen bg-stone-100 [--home-header-height:4rem] [--home-column-gap:1rem] [--home-card-padding:1rem] [--post-action-height:2.75rem] [--toolbar-shadow-color:rgb(28_25_23_/_0.16)]">
    {header}
    <PageContainer columns={columns} data-testid="three-column-layout">
      {left && <Sidebar panel onOverflowChange={setLeftOverflow} data-layout-slot="left">{left}</Sidebar>}
      <main tabIndex={0} aria-label="Main content" className="min-w-0 w-full space-y-4 focus-visible:outline-2 focus-visible:outline-primary focus-visible:outline-offset-2">
        {centerHeader}
        {mobileLeft && <div className="min-[768px]:hidden">{mobileLeft}</div>}
        {center}
      </main>
      {hasRight && <Sidebar panel onOverflowChange={setRightOverflow} data-layout-slot="right">{rightHeader}{right}</Sidebar>}
    </PageContainer>
  </div>
}
