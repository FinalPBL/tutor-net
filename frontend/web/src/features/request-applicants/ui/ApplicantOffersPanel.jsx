import { Link } from 'react-router-dom'
import { useToggleApplicantSaved, useApplicantOffers } from '@/features/request-applicants/model/useApplicantOffers'
import { ROUTES } from '@/shared/config'
import { BookmarkIcon } from '@/shared/ui/icons'
import { getHttpStatus } from '@/shared/api/authErrors'

function formatApplicantError(error, action = 'load') {
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session expired. Sign in again to manage applicants.'
  if (status === 403) return action === 'save'
    ? 'You can save applicants only on your own request.'
    : 'You can view applicants only for your own request.'
  if (status === 404) return 'This request or applicant is no longer available. Refresh the applicant list.'
  if (status === 422) return 'The applicant page request was invalid. Please try again.'
  return action === 'save'
    ? 'We could not update this saved applicant. Please try again.'
    : 'We could not load applicants. Please try again.'
}

function applicantDate(value) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Date unavailable' : date.toLocaleDateString('en-GB')
}

function ApplicantRow({ opportunityId, offer, userId, sessionEpoch, queryKey, onRefresh }) {
  const saved = offer.savedByLearner
  const mutation = useToggleApplicantSaved({
    opportunityId,
    offerId: offer.id,
    savedByLearner: saved,
    userId,
    sessionEpoch,
    queryKey,
  })
  const actionLabel = saved ? 'Remove saved applicant' : 'Save applicant'

  return (
    <li className="rounded-lg border border-stone-200 bg-white p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 flex-1">
          <h4 className="font-semibold text-stone-900">Tutor applicant</h4>
          <p className="mt-1 break-all text-xs text-stone-500">Tutor account: {offer.tutorUserId}</p>
        </div>
        <button
          type="button"
          aria-label={actionLabel}
          aria-pressed={saved}
          aria-busy={mutation.isPending}
          disabled={mutation.isPending}
          onClick={() => mutation.mutate()}
          className={`inline-flex min-h-11 items-center gap-2 rounded-lg border px-3 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:cursor-wait disabled:opacity-60 ${saved ? 'border-primary/30 bg-primary/5 text-primary' : 'border-stone-300 text-stone-700 hover:border-primary hover:text-primary'}`}
        >
          <BookmarkIcon className={`h-4 w-4 ${saved ? 'fill-current' : ''}`} />
          <span>{mutation.isPending ? (saved ? 'Removing…' : 'Saving…') : saved ? 'Saved' : 'Save'}</span>
        </button>
      </div>
      <p className="mt-3 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{offer.message}</p>
      <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-stone-500">
        <span>Offer status: {offer.status}</span>
        <span>Received <time dateTime={offer.createdAt}>{applicantDate(offer.createdAt)}</time></span>
      </div>
      {mutation.isError && <div role="alert" className="mt-3 space-y-2 text-sm text-red-700">
        <p>{formatApplicantError(mutation.error, 'save')}</p>
        {getHttpStatus(mutation.error) === 401 && <Link className="inline-block font-medium underline" to={`${ROUTES.login}?returnTo=${encodeURIComponent(ROUTES.myRequests)}`}>Sign in again</Link>}
        {getHttpStatus(mutation.error) === 404 && <button type="button" className="block font-medium underline" onClick={onRefresh}>Refresh applicants</button>}
      </div>}
    </li>
  )
}

function ApplicantLoadError({ error, onRetry }) {
  return (
    <div role="alert" className="space-y-3 rounded-lg bg-red-50 p-4">
      <p className="text-sm text-red-800">{formatApplicantError(error)}</p>
      {getHttpStatus(error) === 401 && <Link className="inline-block text-sm font-medium text-primary underline" to={`${ROUTES.login}?returnTo=${encodeURIComponent(ROUTES.myRequests)}`}>Sign in again</Link>}
      <button type="button" className="block rounded-lg border border-stone-300 bg-white px-3 py-2 text-sm font-medium" onClick={onRetry}>Try again</button>
    </div>
  )
}

export function ApplicantOffersPanel({ opportunityId, opportunityTitle }) {
  const query = useApplicantOffers(opportunityId)
  const offers = query.data?.pages.flatMap(page => page.items) ?? []

  return (
    <section aria-label={`Applicants for ${opportunityTitle}`} className="mt-3 space-y-3 rounded-xl border border-stone-200 bg-stone-50 p-4">
      <div>
        <h3 className="font-semibold text-stone-900">Tutor applicants</h3>
        <p className="mt-1 text-sm text-stone-600">Save promising applicants to remember them. Saving does not accept or reject an offer.</p>
      </div>
      {!query.userId
        ? <div role="status" className="text-sm text-stone-600">Sign in to view applicants and manage saved applicants.</div>
        : query.isPending
          ? <p role="status" className="text-sm text-stone-600">Loading applicants…</p>
          : query.isError && !query.data
            ? <ApplicantLoadError error={query.error} onRetry={() => query.refetch()} />
            : !offers.length
              ? <p className="text-sm text-stone-600">No tutor offers have been received for this request yet.</p>
              : <>
                <ol className="space-y-3" aria-label="Tutor offers">
                  {offers.map(offer => <ApplicantRow key={`${query.userId}:${query.sessionEpoch}:${offer.id}`} opportunityId={opportunityId} offer={offer} userId={query.userId} sessionEpoch={query.sessionEpoch} queryKey={query.queryKey} onRefresh={() => query.refetch()} />)}
                </ol>
                {query.isFetchNextPageError && <p role="alert" className="text-sm text-red-700">{formatApplicantError(query.error)}</p>}
                {query.hasNextPage && <button
                  type="button"
                  disabled={query.isFetchingNextPage}
                  onClick={() => query.fetchNextPage()}
                  className="min-h-11 rounded-lg border border-stone-300 bg-white px-4 text-sm font-medium disabled:opacity-60"
                >{query.isFetchingNextPage ? 'Loading applicants…' : query.isFetchNextPageError ? 'Try loading more applicants' : 'Load more applicants'}</button>}
              </>}
    </section>
  )
}
