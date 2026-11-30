import { useState } from 'react'
import { ConfirmDialog, PillButton, TextField } from '@/shared/ui'
import { getTutorProfileErrorMessage, profileApi, useTutorProfileMutation } from '@/entities/profile'
import { RATE_UNIT_LABELS, formatRate, validateRate } from '@/features/edit-tutor-profile/model/tutorProfile'
import { QueryNotice, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// One rate per billing unit (PUT/DELETE /tutor/rates/{HOUR|SESSION|MONTH}); amounts are VND.
export function RatesSection({ tutor }) {
  const save = useTutorProfileMutation('setRate')
  const remove = useTutorProfileMutation('deleteRate')
  const [editing, setEditing] = useState(null)
  const [amount, setAmount] = useState('')
  const [fieldError, setFieldError] = useState('')
  const [pendingDelete, setPendingDelete] = useState(null)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const rates = tutor?.rates ?? []
  const busy = save.isPending || remove.isPending
  const byUnit = Object.fromEntries(rates.map(rate => [rate.billingUnit, rate]))
  const open = unit => { setEditing(unit); setAmount(byUnit[unit] ? String(Number(byUnit[unit].amount)) : ''); setFieldError(''); setNotice(''); setError('') }

  async function submit(event) {
    event.preventDefault()
    if (busy) return
    const problem = validateRate(amount)
    setFieldError(problem)
    if (problem) return
    try {
      await save.mutateAsync({ billingUnit: editing, amount: Number(amount.trim()) })
      setEditing(null); setNotice('Rate saved.')
    } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }
  async function confirmDelete() {
    const unit = pendingDelete
    setPendingDelete(null); setNotice(''); setError('')
    try { await remove.mutateAsync(unit); setNotice('Rate removed.') } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }

  return <TutorSection title="Rates">
    {!tutor ? <p className="text-sm text-stone-500">Create your tutor profile first.</p> : <ul className="divide-y divide-stone-200">
      {profileApi.BILLING_UNITS.map(unit => <li key={unit} data-rate-unit={unit} className="py-3">
        {editing === unit ? <form noValidate aria-label={`${RATE_UNIT_LABELS[unit]} rate`} onSubmit={submit} className="space-y-3">
          <TextField id={`rate-${unit}`} label={`${RATE_UNIT_LABELS[unit]} (VND)`} type="number" inputMode="decimal" min={1} required value={amount} error={fieldError} onChange={event => setAmount(event.target.value)} disabled={busy} />
          <div className="flex flex-wrap gap-2"><PillButton type="submit" variant="solid" disabled={busy}>{save.isPending ? 'Saving…' : 'Save rate'}</PillButton><PillButton disabled={busy} onClick={() => setEditing(null)}>Cancel</PillButton></div>
        </form> : <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
          <div><p className="text-xs text-stone-500">{RATE_UNIT_LABELS[unit]}</p><p className="mt-1 text-stone-800">{byUnit[unit] ? formatRate(byUnit[unit]) : 'Not added yet'}</p></div>
          {!editing && <div className="flex gap-2">
            <PillButton disabled={busy} aria-label={`${byUnit[unit] ? 'Edit' : 'Add'} rate: ${RATE_UNIT_LABELS[unit]}`} onClick={() => open(unit)}>{byUnit[unit] ? 'Edit' : 'Add'}</PillButton>
            {byUnit[unit] && <PillButton disabled={busy} aria-label={`Remove rate: ${RATE_UNIT_LABELS[unit]}`} onClick={() => setPendingDelete(unit)}>Remove</PillButton>}
          </div>}
        </div>}
      </li>)}
    </ul>}
    <QueryNotice notice={notice} error={error} />
    <ConfirmDialog open={Boolean(pendingDelete)} title={`Remove the ${RATE_UNIT_LABELS[pendingDelete]?.toLowerCase() ?? ''} rate?`} confirmLabel="Remove" cancelLabel="Keep" onCancel={() => setPendingDelete(null)} onConfirm={confirmDelete} />
  </TutorSection>
}
