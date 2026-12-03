// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Card, StatGrid } from '@/shared/ui'
import { getApplicationSummary, MARKETPLACE_OFFER_STATUS } from '@/entities/opportunity'

export function ApplicationOverview({ applications }) {
  const summary = getApplicationSummary(applications)
  return <Card padding="compact" aria-label="Application summary">
    <h2 className="mb-3 text-base font-semibold text-stone-900">Application summary</h2>
    <StatGrid items={[
      { label: 'Total', value: summary.totals.all },
      { label: 'Pending', value: summary.totals[MARKETPLACE_OFFER_STATUS.PENDING] },
      { label: 'Accepted', value: summary.totals[MARKETPLACE_OFFER_STATUS.ACCEPTED] },
      { label: 'Closed', value: summary.totals[MARKETPLACE_OFFER_STATUS.REJECTED] },
    ]} />
    <p className="mt-3 text-xs text-stone-600">{Math.round(summary.acceptedShare * 100)}% of your offers were accepted</p>
  </Card>
}
