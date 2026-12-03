import { ProfileIconButton, ProfileAddButton } from '@/shared/ui'
import { useState } from 'react'
import { ConfirmDialog, ProfileButton, TextField } from '@/shared/ui'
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

  return <TutorSection title="Teaching rates">
    {!tutor ? <p className="text-sm text-stone-500">Create your tutor profile first.</p> : <ul className="divide-y divide-stone-200">
      {profileApi.BILLING_UNITS.map(unit => <li key={unit} data-rate-unit={unit} className="py-3 first:pt-0 last:pb-0">
        {editing === unit ? <form noValidate aria-label={`${RATE_UNIT_LABELS[unit]} rate`} onSubmit={submit} className="space-y-3">
          <TextField id={`rate-${unit}`} label={`${RATE_UNIT_LABELS[unit]} (VND)`} type="number" inputMode="decimal" min={1} required value={amount} error={fieldError} onChange={event => setAmount(event.target.value)} disabled={busy} />
          <div className="flex flex-wrap gap-2"><ProfileButton type="submit" variant="solid" disabled={busy}>{save.isPending ? 'Saving…' : 'Save rate'}</ProfileButton><ProfileButton disabled={busy} onClick={() => setEditing(null)}>Cancel</ProfileButton></div>
        </form> : <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
          <div className="grid min-w-0 flex-1 gap-1 sm:grid-cols-[7rem_1fr] sm:items-center"><p className="text-sm text-stone-600">{RATE_UNIT_LABELS[unit]}</p><p className="font-medium text-stone-800">{byUnit[unit] ? formatRate(byUnit[unit]) : 'Not added yet'}</p></div>
          {!editing && <div className="flex gap-2">
            {byUnit[unit] ? <ProfileIconButton disabled={busy} aria-label={`Edit rate: ${RATE_UNIT_LABELS[unit]}`} onClick={() => open(unit)}>Edit</ProfileIconButton> : <ProfileAddButton disabled={busy} aria-label={`Add rate: ${RATE_UNIT_LABELS[unit]}`} onClick={() => open(unit)}>Add</ProfileAddButton>}
            {byUnit[unit] && <ProfileIconButton disabled={busy} aria-label={`Remove rate: ${RATE_UNIT_LABELS[unit]}`} onClick={() => setPendingDelete(unit)}>Remove</ProfileIconButton>}
          </div>}
        </div>}
      </li>)}
    </ul>}
    <QueryNotice notice={notice} error={error} />
    <ConfirmDialog buttonComponent={ProfileButton} open={Boolean(pendingDelete)} title={`Remove the ${RATE_UNIT_LABELS[pendingDelete]?.toLowerCase() ?? ''} rate?`} confirmLabel="Remove" cancelLabel="Keep" onCancel={() => setPendingDelete(null)} onConfirm={confirmDelete} />
  </TutorSection>
}
