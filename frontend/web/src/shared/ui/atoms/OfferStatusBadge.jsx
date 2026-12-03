// eslint-disable-next-line no-unused-vars
import React from 'react'
import { CANCELLED_OFFER_CONFIG, OFFER_STATUS_CONFIG } from '@/shared/ui/atoms/offerStatusConfig'
import { StatusBadge } from '@/shared/ui/atoms/StatusBadge'

// `requestStatus` (optional): a declined offer on a CANCELLED request reads "Cancelled", not "Closed".
export function OfferStatusBadge({ status, requestStatus = null, className = '' }) {
  const config = status === 'REJECTED' && requestStatus === 'CANCELLED' ? CANCELLED_OFFER_CONFIG : OFFER_STATUS_CONFIG[status]

  if (!config) return null

  const { Icon } = config

  return (
    <StatusBadge Icon={Icon} role="status" className={`w-28 justify-center py-1 ${config.badgeClassName} ${className}`}>
      {config.label}
    </StatusBadge>
  )
}
