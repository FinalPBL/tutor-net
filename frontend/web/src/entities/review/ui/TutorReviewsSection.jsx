import { useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { TextAreaField } from '@/shared/ui/atoms/TextAreaField'
import {
  COMMENT_LIMIT, createReview, getTutorReputation, getTutorReviews,
  isDuplicateReview, isReviewId, reviewErrorMessage,
} from '../api/reviewApi'

const pageButton = 'rounded-lg border border-neutral-300 px-3 py-2 font-medium hover:bg-stone-50 disabled:opacity-40'

function ReviewForm({ learningRelationshipId, onCreated }) {
  const [rating, setRating] = useState(0)
  const [comment, setComment] = useState('')
  const sending = useRef(false)
  const submit = useMutation({
    mutationFn: createReview,
    retry: false,
    onSuccess: onCreated,
    onError: error => { sending.current = isDuplicateReview(error) },
  })

  function handleSubmit(event) {
    event.preventDefault()
    if (sending.current || !rating) return
    sending.current = true
    submit.mutate({ learningRelationshipId, rating, comment })
  }

  if (submit.isSuccess) return <p role="status" className="font-medium text-primary">Thank you for your review.</p>
  if (isDuplicateReview(submit.error)) return <p role="alert">{reviewErrorMessage(submit.error)}</p>

  return (
    <form aria-label="Write a review" onSubmit={handleSubmit} className="space-y-4 rounded-xl bg-stone-50 p-4">
      <fieldset disabled={submit.isPending}>
        <legend className="font-semibold">Rate your experience</legend>
        <div className="mt-1 flex flex-wrap">
          {[1, 2, 3, 4, 5].map(stars => (
            <label key={stars} className="cursor-pointer">
              <input type="radio" name="rating" value={stars} className="peer sr-only" required
                aria-label={`${stars} ${stars === 1 ? 'star' : 'stars'}`}
                checked={rating === stars} onChange={() => setRating(stars)} />
              <span aria-hidden="true" className={`grid size-10 place-items-center rounded-md text-3xl peer-focus-visible:outline-2 peer-focus-visible:outline-primary ${stars <= rating ? 'text-amber-600' : 'text-neutral-500'}`}>
                {stars <= rating ? '★' : '☆'}
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <TextAreaField label="Comment (optional)" rows={4} value={comment} disabled={submit.isPending}
        maxLength={COMMENT_LIMIT} onChange={event => setComment(event.target.value)}
        hint={`${comment.length} / ${COMMENT_LIMIT} characters`} />
      {submit.isError && <p role="alert" className="text-red-700">{reviewErrorMessage(submit.error)}</p>}
      <button type="submit" disabled={!rating || submit.isPending}
        className="w-full rounded-lg bg-primary px-5 py-3 font-semibold text-white hover:bg-primary-dark disabled:opacity-50 sm:w-auto">
        {submit.isPending ? 'Submitting…' : 'Submit review'}
      </button>
    </form>
  )
}

function Reviews({ userId, tutorId, learningRelationshipId }) {
  const [page, setPage] = useState(0)
  const client = useQueryClient()
  const key = ['tutor-reviews', userId, tutorId]
  const reputation = useQuery({
    queryKey: [...key, 'reputation'],
    queryFn: ({ signal }) => getTutorReputation(tutorId, { signal }),
    retry: false,
  })
  const reviews = useQuery({
    queryKey: [...key, 'list', page],
    queryFn: ({ signal }) => getTutorReviews(tutorId, { page, signal }),
    retry: false,
  })

  function refresh() {
    setPage(0)
    client.invalidateQueries({ queryKey: key })
  }

  const { averageRating, reviewCount } = reputation.data ?? {}
  const result = reviews.data
  const failed = [reputation, reviews].filter(query => query.isError)
  return (
    <section aria-label="Tutor reviews" className="mt-8 space-y-5 border-t border-neutral-200 pt-6 text-sm">
      <h2 className="text-xl font-semibold">Tutor reviews</h2>
      {reputation.isSuccess && (
        <p className="flex flex-wrap items-center gap-3 text-neutral-600">
          <strong className="text-lg text-neutral-900">
            {averageRating == null ? 'Not yet rated' : `${averageRating} / 5`}
          </strong>
          {reviewCount} {reviewCount === 1 ? 'review' : 'reviews'}
        </p>
      )}
      {(reviews.isPending || reputation.isPending) && <p role="status">Loading reviews…</p>}
      {failed.length > 0 && (
        <div role="alert" className="space-y-2">
          <p>{reviewErrorMessage(failed[0].error)}</p>
          <button type="button" className={pageButton} onClick={() => failed.forEach(query => query.refetch())}>Try again</button>
        </div>
      )}
      {reviews.isSuccess && (
        <>
          {!result.items.length && <p>{result.page ? 'No reviews on this page.' : 'No reviews yet.'}</p>}
          <ul className="divide-y divide-neutral-200">
            {result.items.map(review => (
              <li key={review.id} className="space-y-2 py-4">
                {review.status === 'HIDDEN' ? <p className="italic text-neutral-600">Review hidden</p> : (
                  <>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <strong><span aria-hidden="true" className="text-amber-600">★ </span>{review.rating} / 5</strong>
                      <time dateTime={review.createdAt} className="text-xs text-neutral-600">
                        {new Date(review.createdAt).toLocaleDateString()}
                      </time>
                    </div>
                    {review.comment && <p className="whitespace-pre-wrap wrap-anywhere leading-relaxed">{review.comment}</p>}
                  </>
                )}
              </li>
            ))}
          </ul>
          {(result.page > 0 || result.hasNext) && (
            <nav aria-label="Review pages" className="flex flex-wrap items-center justify-between gap-2">
              <button type="button" className={pageButton} disabled={!result.page} onClick={() => setPage(result.page - 1)}>Previous</button>
              <span>Page {result.page + 1}</span>
              <button type="button" className={pageButton} disabled={!result.hasNext} onClick={() => setPage(result.page + 1)}>Next</button>
            </nav>
          )}
        </>
      )}
      {isReviewId(learningRelationshipId) && (
        <ReviewForm key={learningRelationshipId} learningRelationshipId={learningRelationshipId} onCreated={refresh} />
      )}
    </section>
  )
}

export function TutorReviewsSection({ tutorId, learningRelationshipId }) {
  const userId = useSessionUserId()
  if (!isReviewId(tutorId)) return null
  if (!userId) return <p>Sign in to access reviews.</p>
  return <Reviews key={`${userId}:${tutorId}`} userId={userId} tutorId={tutorId} learningRelationshipId={learningRelationshipId} />
}
