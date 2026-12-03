import { OfferSummary } from '@/features/send-offer'
import { CheckIcon, MessageIcon, OfferStatusBadge, OpportunityStatusLabel, PillButton } from '@/shared/ui'
import { formatOpportunityTitle, formatPriceRange, formatPreferredTimes, formatTeachingMode } from '@/shared/utils'

export function AcceptedApplicationSummary({ request, offer, parent, applicantCount, postedTime, onMessage }) {
  return <section data-opportunity-body aria-label="Accepted application">
    <div className="border-y border-green-200 bg-green-50/60 px-5 py-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 items-start gap-2">
          <CheckIcon size="button" className="mt-0.5 h-5 w-5 shrink-0 text-green-700" />
          <h1 className="text-xl font-semibold leading-snug tracking-tight text-stone-900">Your application was accepted</h1>
        </div>
        <OfferStatusBadge status={offer.status} />
      </div>
      <h2 className="mt-3 text-base font-medium leading-relaxed text-stone-700">{formatOpportunityTitle(request.title)}</h2>
      <div className="mt-4 flex flex-col gap-4 sm:flex-row sm:flex-wrap sm:items-end sm:justify-between">
        <div><p className="text-xs font-medium text-stone-500">Accepted rate</p><p className="mt-1 text-lg font-semibold text-stone-900">{offer.rate ? formatPriceRange(offer.rate) : 'Offer rate unavailable'}</p></div>
        <PillButton variant="solid" className="inline-flex min-h-11 items-center justify-center gap-2 px-5" onClick={onMessage}><MessageIcon size="button" />Message Parent</PillButton>
      </div>
    </div>
    <dl className="grid gap-4 px-5 py-5 text-sm sm:grid-cols-2">
      <div><dt className="text-xs font-medium text-stone-500">Schedule · Preferred times</dt><dd className="mt-1 leading-relaxed text-stone-800">{formatPreferredTimes(request.preferredTimes)}</dd></div>
      <div><dt className="text-xs font-medium text-stone-500">Location</dt><dd className="mt-1 leading-relaxed text-stone-800">{request.location}<span className="block text-stone-500">{formatTeachingMode(request.teachingMode)}</span></dd></div>
    </dl>
    <section aria-label="Parent details" className="border-t border-stone-200">
      <h2 className="px-5 pt-4 text-xs font-semibold text-stone-500">Parent</h2>
      {parent}
    </section>
    <section aria-label="Accepted offer summary"><OfferSummary offer={offer} showRate={false} /></section>
    {request.description && <p className="border-t border-stone-100 px-5 py-4 text-sm leading-relaxed text-stone-700">{request.description}</p>}
    <div className="flex flex-wrap gap-x-4 gap-y-2 border-t border-stone-100 px-5 py-3 text-xs leading-relaxed text-stone-500">
      <span>Parent’s budget: {formatPriceRange(request.rate)}</span>
      <span>Applicants (total): {applicantCount}</span><span>Posted: {postedTime}</span>
      <OpportunityStatusLabel status={request.status} />
    </div>
  </section>
}
