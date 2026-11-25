import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Card, HOME_STYLES, OfferStatusBadge, OpportunityTitle } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { formatPriceRange, formatRelativeTime } from '@/shared/utils'

export function YourApplications({ applications }) {
  const { pathname } = useLocation()
  return (
    <Card padding="compact">
      <h2 className={HOME_STYLES.cardTitle}>Your Applications</h2>
      <ul className={HOME_STYLES.itemList}>
        {applications.map((application) => {
          return (
            <li key={application.id}>
              <Link state={{ origin: pathname === ROUTES.notifications ? 'notifications' : 'home' }} to={ROUTES.opportunityDetail(application.opportunityId)} className="group block rounded-lg p-2 text-sm leading-relaxed transition-colors hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
                <div className="flex items-center justify-between gap-2">
                  <OpportunityTitle title={application.title} />
                  <span aria-hidden="true" className="shrink-0 text-stone-400 transition-transform group-hover:translate-x-0.5">›</span>
                </div>
                <div className="mt-1"><OfferStatusBadge status={application.status} /></div>
                <p className="mt-1 truncate text-xs text-stone-500">Applied {formatRelativeTime(application.appliedAgo).replace(/^Applied\s+/i, '')} · Your offer: {formatPriceRange(application.rate)}</p>
              </Link>
            </li>
          )
        })}
      </ul>
      <div className="p-4">
        <Link to={ROUTES.myApplications} className={getPillButtonClassName({ className: 'block w-full py-2 text-center' })}>View all applications</Link>
      </div>
    </Card>
  )
}
