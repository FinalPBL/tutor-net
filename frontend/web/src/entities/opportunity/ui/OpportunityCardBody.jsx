// eslint-disable-next-line no-unused-vars
import React from 'react'
import { getAcceptedOffer } from '@/entities/opportunity/api/opportunityApi'
import { getApplicantCount } from '@/entities/opportunity/model/getApplicantCount'
import { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
import { formatOpportunityTitle, formatPriceRange, formatPreferredTimes, formatTeachingMode } from '@/shared/utils'
import { OfferStatusBadge, OpportunityActionButton, OpportunityStatusLabel } from '@/shared/ui'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'

export function OpportunityCardBody({ opportunity, offer, applications, onOpen, renderAction, canApply = true, headingAs: Heading = 'h2', variant = 'default', density = 'default' }) {
  const viewState = getOpportunityViewState(opportunity, offer)
  const acceptedOffer = getAcceptedOffer(opportunity.id, offer ? [offer] : [])
  const isCompact = density === 'compact'
  const details = variant === 'list'
    ? [
      { label: acceptedOffer ? 'Accepted offer' : 'Your offer', value: formatPriceRange(offer.rate) },
      { label: 'Message', value: offer.message },
      { label: 'Sent', value: offer.appliedAgo.replace(/^Applied\s+/i, 'Sent ') },
    ]
    : [
    { label: 'Location', value: opportunity.location + ' · ' + formatTeachingMode(opportunity.teachingMode) },
    { label: 'Preferred times', value: formatPreferredTimes(opportunity.preferredTimes) },
    { label: 'Applicants (total)', value: getApplicantCount(opportunity, applications ?? offer) },
    ...(variant !== 'application' && acceptedOffer ? [{ label: 'Accepted offer', value: formatPriceRange(acceptedOffer.rate) }] : []),
    ]
  const title = formatOpportunityTitle(opportunity.title)
  const hasAction = canApply && viewState.action.type !== 'none'
  const showPriceFooter = variant !== 'list' && variant !== 'application' || (variant === 'application' && hasAction)
  const priceClass = hasAction
    ? 'flex items-center justify-between gap-3 border-t border-stone-200 px-5 py-4'
    : 'px-5 pb-5'

  return (
    <section data-opportunity-body className={`${POST_HEADER_TOKENS.detailsBody} overflow-hidden rounded-lg border border-stone-200 bg-white`}>
      <div className="px-5 pb-3 pt-5">
        <div className="flex items-center justify-between gap-3">
          <p className="text-xs uppercase tracking-wide text-stone-500"><OpportunityStatusLabel status={opportunity.status} /></p>
          <OfferStatusBadge status={viewState.badgeStatus} />
        </div>
        <Heading className="mt-2 text-lg font-semibold text-stone-900">
          {onOpen ? <button type="button" onClick={onOpen} className="text-left hover:text-primary">{title}</button> : title}
        </Heading>
      </div>
      {isCompact
        ? <p className="truncate px-5 pb-5 text-sm text-stone-600" title={details.map(detail => detail.value).join(' · ')}>{opportunity.location} · {formatTeachingMode(opportunity.teachingMode)} · {formatPreferredTimes(opportunity.preferredTimes)} · {getApplicantCount(opportunity, applications ?? offer)} applicants</p>
        : <dl className={POST_HEADER_TOKENS.detailsGrid}>
          {details.map(({ label, value }) => (
            <div key={label} className="flex justify-between gap-4">
              <dt className="min-w-28 shrink-0 whitespace-nowrap text-stone-500">{label}</dt>
              <dd className="min-w-0 text-right text-stone-800">{value}</dd>
            </div>
          ))}
        </dl>}
      {isCompact
        ? (variant !== 'application' || hasAction) && <div data-opportunity-actions className={`flex items-center gap-3 border-t border-stone-200 px-5 py-4 ${hasAction ? 'justify-between' : ''}`}>
          {variant !== 'application' && <span className="text-sm text-stone-500">Budget: <strong className="font-semibold text-stone-900">{formatPriceRange(opportunity.rate)}</strong></span>}
          {hasAction && (renderAction ? renderAction(viewState.action) : <OpportunityActionButton action={viewState.action} onApply={onOpen} />)}
        </div>
        : showPriceFooter && <div data-opportunity-actions={hasAction ? '' : undefined} className={priceClass}>
          {variant !== 'application' && <span className="text-sm text-stone-500">{Heading === 'h1' ? 'Parent’s budget:' : 'Budget:'} <strong className="font-semibold text-stone-900">{formatPriceRange(opportunity.rate)}</strong></span>}
          {hasAction && (renderAction ? renderAction(viewState.action) : <OpportunityActionButton action={viewState.action} onApply={onOpen} />)}
        </div>}
    </section>
  )
}
