// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link, useLocation } from 'react-router-dom'
import { APPLICATION_TOKENS, Card, HOME_STYLES } from '@/shared/ui'

export function SidebarStatCard({ title, subtitle, count, active = false, linkTarget, density = 'default' }) {
  const location = useLocation()
  const isActive = active || Boolean(linkTarget) && location.pathname === linkTarget
  const isCompact = density === 'compact'
  const content = (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}>
      <Card padding="compact" className={`group relative ${APPLICATION_TOKENS.cardBorder} ${isCompact ? APPLICATION_TOKENS.compactCard : ''} transition-colors ${isActive ? APPLICATION_TOKENS.activeCard : linkTarget ? APPLICATION_TOKENS.inactiveCard : 'border-l-transparent'}`}>
      <span className={`flex ${isCompact ? 'h-full items-center' : 'items-baseline'} justify-between gap-3`}>
        <span className={`${HOME_STYLES.itemTitle} whitespace-nowrap ${isActive ? APPLICATION_TOKENS.activeTitle : ''}`}>{title}</span>
        <span className={APPLICATION_TOKENS.statGroup}>
          {isCompact && subtitle && <span className={APPLICATION_TOKENS.compactMeta} title={subtitle}><span aria-hidden="true" className="h-1.5 w-1.5 shrink-0 rounded-full bg-amber-500" /><span className={APPLICATION_TOKENS.compactPendingText}>{subtitle}</span></span>}
          {count !== undefined && <span className={APPLICATION_TOKENS.statCount}>{count}</span>}
        </span>
      </span>
      {!isCompact && <span className="block text-xs text-stone-500">{subtitle}</span>}
      </Card>
    </div>
  )

  if (!linkTarget) return content
  return <Link to={linkTarget} aria-current={isActive ? 'page' : undefined} className="block rounded-xl focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">{content}</Link>
}
