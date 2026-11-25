import { useMemo, useState } from 'react'
import { addOffer, getOffers } from '@/entities/opportunity'
import { OPPORTUNITY_STATUS } from '@/shared/constants'
import { normalizeProposedRateInput, validateOffer } from '@/features/send-offer/model/validateOffer'
import { PillButton, TextAreaField, TextField } from '@/shared/ui'
import { formatBudgetInput } from '@/features/opportunity-filter/model/formatBudgetInput'
import { formatPriceRange } from '@/shared/utils'

const QUOTA_ERROR_CODE = 'QUOTA_EXCEEDED'

export function SendOfferForm({ opportunity, onSubmitted }) {
  const [proposedRate, setProposedRate] = useState(String(opportunity.rate.min))
  const [message, setMessage] = useState('')
  const [errors, setErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const warning = useMemo(() => {
    const rate = Number(proposedRate)
    return proposedRate !== '' && Number.isFinite(rate) && (rate < opportunity.rate.min || rate > opportunity.rate.max)
  }, [opportunity.rate.max, opportunity.rate.min, proposedRate])

  function handleSubmit(event) {
    event.preventDefault()
    if (opportunity.status !== OPPORTUNITY_STATUS.OPEN) {
      setSubmitError('This request is no longer accepting offers.')
      return
    }
    const nextErrors = validateOffer({ proposedRate, message })
    setErrors(nextErrors)
    if (Object.keys(nextErrors).length) return

    setIsSubmitting(true)
    setSubmitError('')
    try {
      const previousOffers = getOffers()
      const nextOffers = addOffer(opportunity, {
        rate: { ...opportunity.rate, min: Number(proposedRate), max: Number(proposedRate) },
        message: message.trim(),
      })
      if (nextOffers === previousOffers) {
        setSubmitError('You have already sent an offer for this request.')
        return
      }
      setSubmitted(true)
      onSubmitted()
    } catch (error) {
      setSubmitError(error?.code === QUOTA_ERROR_CODE
        ? 'Your subscription plan has reached its tutor offer limit.'
        : 'We could not send your offer. Please try again.')
    } finally {
      setIsSubmitting(false)
    }
  }

  if (submitted) return <p role="status" className="rounded-lg bg-green-50 p-3 text-sm font-medium text-green-700">Your offer is pending review.</p>

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <TextField id="detail-proposed-rate" label={`Proposed rate (${opportunity.rate.currency} / ${opportunity.rate.unit})`} type="text" inputMode="numeric" value={formatBudgetInput(proposedRate)} onChange={event => setProposedRate(normalizeProposedRateInput(event.target.value))} suffix="₫" className="[&_input]:pr-10" error={errors.proposedRate} hint={`Poster's budget: ${formatPriceRange(opportunity.rate)}`} required />
      {warning && <p className="text-xs text-amber-700">This rate is outside the poster's budget. You can still send it.</p>}
      <div>
        <TextAreaField id="detail-offer-message" label="Message" placeholder="Introduce yourself and explain how you can help." value={message} onChange={event => setMessage(event.target.value)} maxLength={500} required />
        <p className="mt-1 text-right text-xs text-stone-500">{message.length}/500</p>
      </div>
      {errors.message && <p role="alert" className="text-sm text-red-600">{errors.message}</p>}
      {submitError && <p role="alert" className="text-sm text-red-700">{submitError}</p>}
      <PillButton type="submit" variant="solid" className="w-full" disabled={opportunity.status !== OPPORTUNITY_STATUS.OPEN || isSubmitting || Object.keys(validateOffer({ proposedRate, message })).length > 0}>{isSubmitting ? 'Sending…' : 'Send offer'}</PillButton>
    </form>
  )
}
