// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'

export function HomeLayout({ header, left, center, right, mobileLeft = null, centerHeader = null, rightHeader = null }) {
  return (
    <div className="min-h-screen bg-stone-100 [--home-header-height:4rem] [--home-column-gap:1rem] [--home-card-padding:1rem] [--post-action-height:2.75rem] [--toolbar-shadow-color:rgb(28_25_23_/_0.16)]">
      {header}
      <div data-testid="three-column-layout" className={`mx-auto ${HOME_LAYOUT_TOKENS.container} grid grid-cols-1 ${HOME_LAYOUT_TOKENS.maxWidth} ${HOME_LAYOUT_TOKENS.outerPadding} ${HOME_LAYOUT_TOKENS.gap} py-6 ${HOME_LAYOUT_TOKENS.grid}`}>
        <aside data-layout-slot="left" className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.leftRail} ${HOME_LAYOUT_TOKENS.railMask} ${HOME_LAYOUT_TOKENS.slot} min-w-0`}><div className={`${HOME_LAYOUT_TOKENS.sidebarColumn} ${HOME_LAYOUT_TOKENS.sideCardContainer}`}>{left}</div></aside>
        <main className={`order-1 min-[768px]:order-none ${HOME_LAYOUT_TOKENS.center} ${HOME_LAYOUT_TOKENS.slot}`}>
          {centerHeader}
          {mobileLeft && <div className="min-[768px]:hidden">{mobileLeft}</div>}
          {center}
        </main>
        <aside data-layout-slot="right" className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.rightRail} ${HOME_LAYOUT_TOKENS.railMask} ${HOME_LAYOUT_TOKENS.slot} min-w-0`}><div className={HOME_LAYOUT_TOKENS.sideCardContainer}><div className="hidden min-[768px]:block">{rightHeader}</div>{right}</div></aside>
      </div>
      <style>{`@media (max-height: 36rem) { [data-layout-slot="left"], [data-layout-slot="right"] { position: static; } [data-testid="applications-filter-rail"] { height: auto; } }`}</style>
    </div>
  )
}
