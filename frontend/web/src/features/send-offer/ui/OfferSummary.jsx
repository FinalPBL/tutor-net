// eslint-disable-next-line no-unused-vars
import React from 'react'
import { formatPriceRange } from '@/shared/utils'

export function OfferSummary({ offer }) {
  return (
    <dl className="grid gap-2 border-t border-stone-200 px-5 py-4 text-sm sm:grid-cols-2">
      <div>
        <dt className="text-stone-500">Your offer</dt>
        <dd className="font-medium">{formatPriceRange(offer.rate)}</dd>
      </div>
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
