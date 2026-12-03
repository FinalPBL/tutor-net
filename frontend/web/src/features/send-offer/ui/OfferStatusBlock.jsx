import { OFFER_STATUS } from '@/shared/constants'
import { OfferSummary } from '@/features/send-offer/ui/OfferSummary'
import { OfferStatusBadge, PillButton } from '@/shared/ui'
import { WithdrawOfferButton } from '@/features/send-offer/ui/WithdrawOfferButton'

const TONE_CLASSES = Object.freeze({
  success: 'border-green-200 bg-green-50 text-green-800',
  warning: 'border-amber-200 bg-amber-50 text-amber-800',
  muted: 'border-stone-200 bg-stone-50 text-stone-600',
})

export function OfferStatusBlock({ viewState, offer, onWithdraw, onMessage, showBadge = true, showAction = true, showRate = true }) {
  if (!viewState.notice) return null
  return (
    <section className={`border-t p-5 ${TONE_CLASSES[viewState.notice.tone]}`} aria-label="Offer status">
      <div className="flex items-center justify-between gap-3">
        <p className="font-semibold">{viewState.notice.text}</p>
        {showBadge && viewState.badgeStatus && <OfferStatusBadge status={viewState.badgeStatus} />}
      </div>
      {[OFFER_STATUS.PENDING, OFFER_STATUS.ACCEPTED].includes(offer?.status) && (
        <>
          <OfferSummary showRate={showRate} showAcceptedLabel={false} offer={offer} />
          {showAction && offer.status === OFFER_STATUS.PENDING && <div className="mt-4"><WithdrawOfferButton action={viewState.action} onConfirm={onWithdraw} /></div>}
        </>
      )}
      {showAction && offer?.status === OFFER_STATUS.ACCEPTED && <PillButton className="mt-4" onClick={onMessage}>Message</PillButton>}
    </section>
  )
}
