import { OFFER_STATUS } from '@/shared/constants'
import { CheckIcon, ClockIcon, CloseIcon } from '@/shared/ui/icons'

export const OFFER_STATUS_CONFIG = Object.freeze({
  // FIX-18: one vocabulary with the request badge — Pending, Matched, Closed, Cancelled.
  [OFFER_STATUS.ACCEPTED]: {
    label: 'Matched',
    Icon: CheckIcon,
    badgeClassName: 'border-green-200 bg-green-50 text-green-700',
    action: { type: 'button', kind: 'message', label: 'Message', variant: 'outline' },
    notice: { text: 'Your offer was accepted', tone: 'success' },
  },
  [OFFER_STATUS.PENDING]: {
    label: 'Pending',
    Icon: ClockIcon,
    badgeClassName: 'border-amber-200 bg-amber-50 text-amber-700',
    action: { type: 'button', kind: 'withdraw', label: 'Withdraw', variant: 'outline' },
    notice: { text: 'Your offer is pending', tone: 'warning' },
  },
  [OFFER_STATUS.REJECTED]: {
    label: 'Closed',
    Icon: CloseIcon,
    badgeClassName: 'border-stone-200 bg-stone-50 text-stone-600',
    action: { type: 'none' },
    notice: { text: 'Another tutor was selected', tone: 'muted' },
  },
  [OFFER_STATUS.WITHDRAWN]: {
    label: 'Withdrawn',
    Icon: CloseIcon,
    badgeClassName: 'border-stone-200 bg-stone-50 text-stone-600',
    action: { type: 'none' },
    notice: { text: 'You withdrew your application', tone: 'muted' },
  },
})

// A REJECTED offer on a request the learner cancelled (Marketplace rejects pending offers on cancel).
export const CANCELLED_OFFER_CONFIG = Object.freeze({
  label: 'Cancelled',
  Icon: CloseIcon,
  badgeClassName: 'border-stone-200 bg-stone-50 text-stone-600',
  action: { type: 'none' },
  notice: { text: 'The learner cancelled this request', tone: 'muted' },
})

// UI-REG-05: a request badge and an offer badge that mean the same thing show once, with the offer's
// caption under it. Matched request + accepted offer → "Matched" + "Your offer was accepted";
// cancelled request + offer declined by that cancel → "Cancelled" + "The learner cancelled this request".
// Any other pair keeps both badges, the offer one labelled "Your offer".
export function mergedOfferCaption(requestStatus, offerStatus) {
  if (requestStatus === 'CLOSED' && offerStatus === OFFER_STATUS.ACCEPTED) return OFFER_STATUS_CONFIG[OFFER_STATUS.ACCEPTED].notice.text
  if (requestStatus === 'CANCELLED' && offerStatus === OFFER_STATUS.REJECTED) return CANCELLED_OFFER_CONFIG.notice.text
  return null
}
