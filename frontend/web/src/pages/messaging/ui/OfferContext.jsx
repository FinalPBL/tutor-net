// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { Link } from 'react-router-dom'
import { formatCreated, useMyOffers, useMyRelationships, useOpportunity, useOpportunityOffers } from '@/entities/opportunity'
import { CheckIcon, ChevronRightIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { acceptedOffer, matchedContexts } from '../model/offerContext'

function MatchedRequest({ match, myOffers }) {
  const request = useOpportunity(match.opportunityId)
  const learner = match.viewerRole === 'learner'
  const requestOffers = useOpportunityOffers(match.opportunityId, { enabled: learner, staleTime: 60_000 })
  const offers = learner ? requestOffers : myOffers
  const offer = acceptedOffer(offers.data, match)
  const title = request.data?.title || (request.isPending ? 'Loading request…' : 'Tutoring request')
  return (
    <li data-offer-context={match.acceptedOfferId} className="messaging-offer">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-xs font-semibold text-emerald-700"><CheckIcon className="h-3.5 w-3.5" />Matched</span>
        <Link to={ROUTES.opportunityDetail(match.opportunityId)} className="min-w-0 break-words text-sm font-semibold text-stone-900 hover:text-primary hover:underline">{title}</Link>
        {match.createdAt && <span className="text-xs text-stone-500">{formatCreated(match.createdAt)}</span>}
        <Link to={ROUTES.opportunityDetail(match.opportunityId)} className="ml-auto text-xs font-semibold text-primary hover:underline">View Request</Link>
      </div>
      {offer?.message
        ? <blockquote className="mt-1.5 line-clamp-3 whitespace-pre-wrap break-words border-l-2 border-primary/30 pl-2 text-sm text-stone-700" title={offer.message}><span className="sr-only">Original offer message: </span>{offer.message}</blockquote>
        : offers.isPending ? <p className="mt-1 text-xs text-stone-500">Loading the offer…</p>
          : offers.isError ? <p className="mt-1 text-xs text-stone-500">The offer message isn’t available right now.</p>
            : offer ? <p className="mt-1 text-xs text-stone-500">The offer had no message.</p> : null}
    </li>
  )
}

// Above the messages: the matched requests between the two members. Collapsed by default to keep the
// chat in view: the summary names how many and the newest request; the list (with each accepted
// offer's original message) is read and shown only when the member opens it. Nothing is written to the chat.
export function OfferContext({ me, peerUserId }) {
  const [open, setOpen] = useState(false)
  const relationships = useMyRelationships()
  const matches = matchedContexts(relationships.data, me, peerUserId)
  const tutorSide = matches.some(match => match.viewerRole === 'tutor')
  const myOffers = useMyOffers({ enabled: open && tutorSide })
  const latest = useOpportunity(matches[0]?.opportunityId)
  if (!matches.length) return null
  return (
    <details open={open} onToggle={event => setOpen(event.currentTarget.open)} className="messaging-offer-context">
      <summary className="flex min-h-9 cursor-pointer list-none items-center gap-2 text-sm">
        <ChevronRightIcon aria-hidden="true" className="messaging-offer-chevron h-4 w-4 shrink-0 text-stone-500" />
        <span className="shrink-0 font-semibold text-stone-800">Matched requests ({matches.length})</span>
        {latest.data?.title && <span className="min-w-0 truncate text-stone-600" title={latest.data.title}><span aria-hidden="true">· </span><span className="sr-only">Latest: </span>{latest.data.title}</span>}
      </summary>
      {open && <ul aria-label="Matched requests" className="messaging-offer-list">{matches.map(match => <MatchedRequest key={match.id ?? match.acceptedOfferId} match={match} myOffers={myOffers} />)}</ul>}
    </details>
  )
}
