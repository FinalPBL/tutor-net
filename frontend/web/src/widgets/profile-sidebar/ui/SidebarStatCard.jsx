// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link, useLocation } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Card, BriefcaseIcon, FileIcon, UsersIcon, ChevronRightIcon } from '@/shared/ui'

const ICONS = { [ROUTES.findRequests]: BriefcaseIcon, [ROUTES.myRequests]: FileIcon, [ROUTES.myApplications]: FileIcon, [ROUTES.network]: UsersIcon }
export function SidebarStatCard({ title, subtitle, count, active = false, linkTarget, Icon = ICONS[linkTarget], embedded = false }) {
  const location = useLocation()
  const isActive = active || Boolean(linkTarget) && location.pathname === linkTarget
  const Container = embedded ? 'div' : Card
  const content = <Container padding={embedded ? undefined : 'compact'} className={`min-w-0 w-full ${embedded ? 'rounded-lg px-3 py-3' : ''} ${APPLICATION_TOKENS.cardBorder} transition-colors ${isActive ? APPLICATION_TOKENS.activeCard : linkTarget ? APPLICATION_TOKENS.inactiveCard : 'border-l-transparent'}`}>
    <div className="flex min-w-0 items-start gap-2">
      {Icon && <Icon className="mt-0.5 h-4 w-4 shrink-0 text-primary" />}
      <div className="min-w-0 flex-1 [overflow-wrap:anywhere]">
        <p className={`text-sm font-semibold leading-5 text-stone-900 ${isActive ? APPLICATION_TOKENS.activeTitle : ''}`}>{title}</p>
        {subtitle && <p className="mt-1 text-xs leading-5 text-stone-600">{subtitle}</p>}
      </div>
      {count !== undefined && <span className="shrink-0 text-sm font-semibold text-primary">{count}</span>}
      {linkTarget && <ChevronRightIcon className="mt-0.5 h-4 w-4 shrink-0 text-stone-400" />}
    </div>
  </Container>
  return linkTarget ? <Link to={linkTarget} aria-current={isActive ? 'page' : undefined} className="block min-w-0 rounded-xl focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">{content}</Link> : content
}
