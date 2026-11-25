import { useEffect, useRef, useState } from 'react'
import { PillButton, TextAreaField, TextField } from '@/shared/ui'
import { formatPriceRange } from '@/shared/utils'

const MIN_PROPOSED_RATE = 1
const MESSAGE_MAX_LENGTH = 1000

export function ApplyOpportunityModal({ opportunity, onClose, onSubmit }) {
  const dialogRef = useRef(null)
  const [proposedRate, setProposedRate] = useState(String(opportunity.rate.min))
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    const dialog = dialogRef.current
    dialog.showModal()
    return () => dialog.close()
  }, [])

  function handleSubmit(event) {
    event.preventDefault()
    const amount = Number(proposedRate)
    if (!Number.isFinite(amount) || amount < MIN_PROPOSED_RATE) {
      setError('Enter a positive proposed rate.')
      return
    }
    if (!message.trim()) {
      setError('Please add a message.')
      return
    }
    onSubmit({
      rate: { ...opportunity.rate, min: amount, max: amount },
      message: message.trim(),
    })
  }

  return (
    <dialog ref={dialogRef} onCancel={onClose} aria-labelledby="apply-title" className="fixed inset-0 m-auto w-full max-w-lg rounded-xl bg-white p-6 shadow-xl backdrop:bg-black/40">
      <form onSubmit={handleSubmit} className="space-y-4">
        <h2 id="apply-title" className="text-xl font-bold">Apply for {opportunity.title}</h2>
        <p className="text-sm text-stone-500">Listed rate: {formatPriceRange(opportunity.rate)}</p>
        <TextField id="proposed-rate" label={'Proposed rate (' + opportunity.rate.currency + ' / ' + opportunity.rate.unit + ')'} type="number" min={MIN_PROPOSED_RATE} step="any" required value={proposedRate} onChange={event => setProposedRate(event.target.value)} />
        <TextAreaField id="application-message" label="Message" required maxLength={MESSAGE_MAX_LENGTH} value={message} onChange={event => setMessage(event.target.value)} />
        {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
        <div className="flex justify-end gap-3">
          <PillButton onClick={onClose}>Cancel</PillButton>
          <button type="submit" className="rounded-full bg-primary px-5 py-2 font-semibold text-white">Submit application</button>
        </div>
      </form>
    </dialog>
  )
}
