import { CheckIcon, ClockIcon, CloseIcon } from '@/shared/ui/icons'
import { StatusBadge } from '@/shared/ui/atoms/StatusBadge'

// FIX-18: status of a tutoring request (Marketplace OPEN | CLOSED | CANCELLED), same pill as
// OfferStatusBadge. CLOSED only happens when the learner accepts an offer, so it reads "Matched".
const REQUEST_STATUS_BADGE = Object.freeze({
  OPEN: { label: 'Open', Icon: ClockIcon, className: 'border-emerald-200 bg-emerald-50 text-emerald-700' },
  CLOSED: { label: 'Matched', Icon: CheckIcon, className: 'border-green-200 bg-green-50 text-green-700' },
  CANCELLED: { label: 'Cancelled', Icon: CloseIcon, className: 'border-stone-200 bg-stone-50 text-stone-600' },
})

export function RequestStatusBadge({ status, className = '' }) {
  const config = REQUEST_STATUS_BADGE[status]
  if (!config) return null
  const { Icon } = config
  return (
    <StatusBadge Icon={Icon} data-request-status={status} className={`${config.className} ${className}`}>
      {config.label}
    </StatusBadge>
  )
}
