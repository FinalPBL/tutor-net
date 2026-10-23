// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'

export function HomeLayout({ header, left, center, right, mobileLeft = null }) {
  return (
    <div className="min-h-screen bg-stone-100 [--home-header-height:4rem] [--home-sidebar-gap:1rem] [--home-sidebar-top:calc(var(--home-header-height)+var(--home-sidebar-gap))]">
      {header}
      <div className={`mx-auto grid max-w-6xl grid-cols-1 ${HOME_LAYOUT_TOKENS.gap} px-4 py-6 ${HOME_LAYOUT_TOKENS.grid}`}>
        <aside className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.railScroll} ${HOME_LAYOUT_TOKENS.slot}`}>{left}</aside>
        <main className={`${HOME_LAYOUT_TOKENS.center} ${HOME_LAYOUT_TOKENS.slot}`}>
          {mobileLeft && <div className="lg:hidden">{mobileLeft}</div>}
          {center}
        </main>
        <aside className={`${HOME_LAYOUT_TOKENS.rail} ${HOME_LAYOUT_TOKENS.railScroll} scroll-pt-0 ${HOME_LAYOUT_TOKENS.slot}`}>{right}</aside>
      </div>
    </div>
  )
}
