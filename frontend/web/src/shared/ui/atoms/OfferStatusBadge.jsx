// eslint-disable-next-line no-unused-vars
import React from 'react'
import { OFFER_STATUS_CONFIG } from '@/shared/ui/atoms/offerStatusConfig'

export function OfferStatusBadge({ status, className = '' }) {
  const config = OFFER_STATUS_CONFIG[status]

  if (!config) return null

  const { Icon } = config

  return (
    <span role="status" className={`inline-flex w-28 shrink-0 items-center justify-center whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-semibold ${config.badgeClassName} ${className}`}>
      <Icon className="mr-1 h-3.5 w-3.5" />
      {config.label}
    </span>
  )
}
