import { OFFER_STATUS } from '@/shared/constants'
import { CheckIcon, ClockIcon, CloseIcon } from '@/shared/ui/icons'

export const OFFER_STATUS_CONFIG = Object.freeze({
  [OFFER_STATUS.ACCEPTED]: {
    label: 'Accepted',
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
    label: 'Not selected',
    Icon: CloseIcon,
    badgeClassName: 'border-red-200 bg-stone-50 text-red-700',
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
