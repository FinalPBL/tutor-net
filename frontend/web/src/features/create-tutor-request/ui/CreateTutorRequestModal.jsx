import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { SUBJECTS, GRADES, TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { Dialog, PillButton, SelectField, TextField, TextAreaField } from '@/shared/ui'
import { toggleSelection } from '@/shared/model'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { LOCATION_OPTIONS, DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { PriceRangeInput } from '@/features/opportunity-filter/ui/PriceRangeInput'
import { INITIAL_REQUEST, REQUEST_DESCRIPTION_MAX, QUOTA_EXCEEDED, REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { validateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { createTutorRequest, updateTutorRequest } from '@/features/create-tutor-request/model/createTutorRequest'

function getInitialValues(request) {
  if (!request) return INITIAL_REQUEST
  const groupedTimes = new Map()
  for (const slot of request.preferredTimes ?? []) {
    const time = Object.entries(REQUEST_TIME_RANGES).find(([, range]) => range.startTime === slot.startTime && range.endTime === slot.endTime)?.[0]
    if (!time) continue
    groupedTimes.set(time, [...(groupedTimes.get(time) ?? []), slot.dayOfWeek])
  }
  return {
    subjectId: request.subjectId,
    gradeId: request.gradeId,
    teachingMode: request.teachingMode,
    area: request.location,
    budgetMin: String(request.rate.min),
    budgetMax: String(request.rate.max),
    days: [...new Set([...groupedTimes.values()].flat())],
    times: [...groupedTimes.keys()],
    description: request.description ?? '',
  }
}

export function CreateTutorRequestModal({ user, request = null, onClose, onSuccess }) {
  const [values, setValues] = useState(() => getInitialValues(request))
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState(null)
  const locked = useRef(false)
  const errors = validateTutorRequest(values)
  const update = (key, value) => setValues(current => ({ ...current, [key]: value }))
  const toggle = (key, value) => setValues(current => ({ ...current, [key]: toggleSelection(current[key], value) }))
  async function submit(event) {
    event.preventDefault()
    if (locked.current || Object.keys(errors).length) return
    locked.current = true
    setSubmitting(true)
    setError(null)
    try {
      if (request) await updateTutorRequest(user, request, values)
      else await createTutorRequest(user, values)
      onSuccess(request ? 'Tutoring request updated.' : 'Tutoring request created.')
      onClose()
    } catch (failure) {
      setError({ message: failure.message || 'Could not create your request. Please try again.', quota: failure.code === QUOTA_EXCEEDED })
    } finally {
      locked.current = false
      setSubmitting(false)
    }
  }
  return (
    <Dialog open title={request ? 'Edit tutor request' : 'Create tutor request'} onClose={onClose} busy={submitting}>
      <form onSubmit={submit} className="space-y-4">
        <fieldset disabled={submitting} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <SelectField id="request-subject" label="Subject" required placeholder="Choose subject" options={SUBJECTS} value={values.subjectId} onChange={event => update('subjectId', event.target.value)} />
            <SelectField id="request-grade" label="Grade" required placeholder="Choose grade" options={GRADES} value={values.gradeId} onChange={event => update('gradeId', event.target.value)} />
          </div>
          <SelectField id="request-mode" label="Teaching mode" required options={TEACHING_MODE_OPTIONS} value={values.teachingMode} onChange={event => update('teachingMode', event.target.value)} />
          <TextField id="request-area" label="Da Nang district" required role="combobox" list="request-districts" aria-autocomplete="list" size="filter" value={values.area} onChange={event => update('area', event.target.value)} />
          <datalist id="request-districts">{LOCATION_OPTIONS.map(area => <option key={area} value={area} />)}</datalist>
          <PriceRangeInput min={values.budgetMin} max={values.budgetMax} onChange={update} error={values.budgetMin && values.budgetMax ? errors.budget : ''} />
          <div><p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred days *</p><ChipGroup label="Preferred days" options={DAY_OPTIONS} values={values.days} onToggle={value => toggle('days', value)} /></div>
          <div><p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred times *</p><ChipGroup label="Preferred times" options={TIME_OPTIONS} values={values.times} onToggle={value => toggle('times', value)} /></div>
          <TextAreaField id="request-description" label="Description (optional)" maxLength={REQUEST_DESCRIPTION_MAX} rows={3} value={values.description} onChange={event => update('description', event.target.value)} />
          <p className="text-right text-xs text-stone-500">{values.description.length}/{REQUEST_DESCRIPTION_MAX}</p>
        </fieldset>
        <div aria-live="polite">{error && <p role="alert" className="text-sm text-red-700">{error.message} {error.quota && <Link to={ROUTES.upgrade} className="font-semibold text-primary underline">Upgrade</Link>}</p>}</div>
        <div className="flex justify-end gap-2">
          <PillButton disabled={submitting} onClick={onClose}>Cancel</PillButton>
          <PillButton type="submit" variant="solid" disabled={submitting || Object.keys(errors).length > 0}>{submitting ? 'Saving…' : request ? 'Save changes' : 'Create request'}</PillButton>
        </div>
      </form>
    </Dialog>
  )
}
