// eslint-disable-next-line no-unused-vars
import React from 'react'
import { OFFER_STATUS } from '@/shared/constants'
import { formatPriceRange } from '@/shared/utils'

export function OfferSummary({ offer, showAcceptedLabel = true, showRate = true }) {
  return (
    <dl className="grid gap-2 border-t border-stone-200 px-5 py-4 text-sm sm:grid-cols-2">
      {showRate && <div>
        <dt className="text-stone-500">{showAcceptedLabel && offer.status === OFFER_STATUS.ACCEPTED ? 'Accepted offer' : 'Your offer'}</dt>
        <dd className="font-medium">{offer.rate ? formatPriceRange(offer.rate) : 'Offer rate unavailable'}</dd>
      </div>}
      <div>
        <dt className="text-stone-500">Sent</dt>
        <dd className="font-medium">{offer.appliedAgo.replace(/^Applied\s+/i, '')}</dd>
      </div>
      <div className="sm:col-span-2">
        <dt className="text-stone-500">Message</dt>
        <dd className="break-words font-medium" title={offer.message}>{offer.message}</dd>
      </div>
    </dl>
  )
}
