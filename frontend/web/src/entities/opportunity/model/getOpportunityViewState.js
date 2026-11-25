import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { OFFER_STATUS_CONFIG } from '@/shared/ui/atoms/offerStatusConfig'

const CLOSED_ACTION = Object.freeze({ type: 'button', label: 'Closed', disabled: true, variant: 'muted' })

export function getOpportunityViewState(post, offer) {
  const opportunity = post?.request ?? post
  const offerConfig = offer?.status ? OFFER_STATUS_CONFIG[offer.status] : undefined

  if (offerConfig) {
    return {
      badgeStatus: offer.status,
      action: offerConfig.action,
      notice: offerConfig.notice,
    }
  }

  return {
    badgeStatus: undefined,
    action: opportunity?.status === OPPORTUNITY_STATUS.OPEN && offer?.status !== OFFER_STATUS.WITHDRAWN
    ? { type: 'button', label: 'Apply', variant: 'solid' }
    : CLOSED_ACTION,
    notice: opportunity?.status === OPPORTUNITY_STATUS.OPEN && offer?.status !== OFFER_STATUS.WITHDRAWN
      ? undefined
      : offer?.status === OFFER_STATUS.WITHDRAWN
        ? { text: 'You withdrew your application', tone: 'muted' }
        : { text: 'This request is no longer accepting offers', tone: 'muted' },
  }
}
