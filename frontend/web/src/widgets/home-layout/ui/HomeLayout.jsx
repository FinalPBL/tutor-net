// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'
import './homeLayout.css'

// Shared shell of every signed-in page with side rails (FIX-15). The navbar is sticky; on wide
// screens both rails stay pinned below it and scroll on their own only when taller than the
// viewport, so the center is the only part that moves with the page.
//   variant="page"      the document scrolls the center (default).
//   variant="workspace" the shell fills the viewport and the page's own list scrolls inside the
//                       center (Find Requests, My Applications); see homeLayout.css.
export function HomeLayout({ header, left, center, right, mobileLeft = null, centerHeader = null, rightHeader = null, variant = 'page' }) {
  return (
    <div data-layout-variant={variant} className="home-layout min-h-screen bg-stone-100 [--home-header-height:4rem] [--home-column-gap:1rem] [--home-card-padding:1rem] [--post-action-height:2.75rem] [--toolbar-shadow-color:rgb(28_25_23_/_0.16)] [--home-rail-top:calc(var(--home-header-height)+1.5rem)] [--home-rail-max-height:calc(100dvh-var(--home-rail-top)-1.5rem)]">
      {header}
      <div data-testid="three-column-layout" className={`mx-auto ${HOME_LAYOUT_TOKENS.container} grid grid-cols-1 ${HOME_LAYOUT_TOKENS.maxWidth} ${HOME_LAYOUT_TOKENS.outerPadding} ${HOME_LAYOUT_TOKENS.gap} py-6 ${HOME_LAYOUT_TOKENS.grid}`}>
        <aside data-layout-slot="left" className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.leftRail} ${HOME_LAYOUT_TOKENS.railMask} ${HOME_LAYOUT_TOKENS.slot} min-w-0`}>
          <div data-rail-scroll className={`${HOME_LAYOUT_TOKENS.leftRailScroll} ${HOME_LAYOUT_TOKENS.sidebarColumn} ${HOME_LAYOUT_TOKENS.sideCardContainer}`}>{left}</div>
        </aside>
        <main className={`order-1 min-[768px]:order-none ${HOME_LAYOUT_TOKENS.center} ${HOME_LAYOUT_TOKENS.slot}`}>
          {centerHeader}
          {mobileLeft && <div className="min-[768px]:hidden">{mobileLeft}</div>}
          {center}
        </main>
        <aside data-layout-slot="right" className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.rightRail} ${HOME_LAYOUT_TOKENS.railMask} ${HOME_LAYOUT_TOKENS.slot} min-w-0`}>
          <div data-rail-scroll className={`${HOME_LAYOUT_TOKENS.rightRailScroll} ${HOME_LAYOUT_TOKENS.sideCardContainer}`}><div className="hidden min-[768px]:block">{rightHeader}</div>{right}</div>
        </aside>
      </div>
    </div>
  )
}
