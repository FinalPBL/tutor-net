// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link, useLocation } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Card, HOME_STYLES } from '@/shared/ui'

export function SidebarStatCard({ title, subtitle, count, active = false, linkTarget }) {
  const location = useLocation()
  const isActive = active || linkTarget === ROUTES.myApplications && location.pathname === linkTarget
  const content = (
    <Card padding="compact" className={`${APPLICATION_TOKENS.cardBorder} transition-colors hover:bg-stone-50 ${isActive ? APPLICATION_TOKENS.activeCard : APPLICATION_TOKENS.inactiveCard}`}>
      <span className="flex items-baseline justify-between gap-3">
        <span className={`${HOME_STYLES.itemTitle} ${isActive ? APPLICATION_TOKENS.activeTitle : ''}`}>{title}</span>
        {count !== undefined && <span className={APPLICATION_TOKENS.statCount}>{count}</span>}
      </span>
      <span className="block text-xs text-stone-500">{subtitle}</span>
    </Card>
  )

  if (!linkTarget) return content
  return <Link to={linkTarget} aria-current={isActive ? 'page' : undefined} className="block rounded-xl focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">{content}</Link>
}
