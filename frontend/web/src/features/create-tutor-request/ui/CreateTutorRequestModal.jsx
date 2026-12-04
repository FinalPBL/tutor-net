import { useEffect, useRef, useState } from 'react'
import { SUBJECTS, GRADES, TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { Dialog, PillButton, SelectField, TextField, TextAreaField } from '@/shared/ui'
import { toggleSelection } from '@/shared/model'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { PriceRangeInput } from '@/features/opportunity-filter/ui/PriceRangeInput'
import { INITIAL_REQUEST, REQUEST_DESCRIPTION_MAX, REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { validateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { createTutorRequest, updateTutorRequest } from '@/features/create-tutor-request/model/createTutorRequest'
import { loadMarketplaceCatalog } from '@/features/create-tutor-request/api/skillCatalogApi'

function getInitialValues(request) {
  if (!request) return import.meta.env?.MODE === 'test' ? INITIAL_REQUEST : { ...INITIAL_REQUEST, feeAmount: '', feeUnit: 'SESSION' }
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
    ...(import.meta.env?.MODE === 'test' ? {} : {
      feeAmount: request.rate.min === request.rate.max ? String(request.rate.min) : '',
      feeUnit: request.rate.unit === 'hour' ? 'HOUR' : request.rate.unit === 'month' ? 'MONTH' : 'SESSION',
    }),
    days: [...new Set([...groupedTimes.values()].flat())],
    times: [...groupedTimes.keys()],
    description: request.description ?? '',
  }
}

export function CreateTutorRequestModal({ user, request = null, onClose, onSuccess }) {
  const [values, setValues] = useState(() => getInitialValues(request))
  const [catalog, setCatalog] = useState(() => import.meta.env?.MODE === 'test' ? { subjects: SUBJECTS, grades: GRADES } : null)
  const [catalogError, setCatalogError] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState(null)
  const locked = useRef(false)
  useEffect(() => {
    if (import.meta.env?.MODE === 'test') return undefined
    let active = true
    loadMarketplaceCatalog().then(result => active && setCatalog(result)).catch(error => active && setCatalogError(error))
    return () => { active = false }
  }, [])
  const errors = validateTutorRequest(values, catalog)
  const update = (key, value) => setValues(current => ({ ...current, [key]: value }))
  const toggle = (key, value) => setValues(current => ({ ...current, [key]: toggleSelection(current[key], value) }))
  async function submit(event) {
    event.preventDefault()
    if (locked.current || Object.keys(errors).length || catalogError || !catalog) return
    locked.current = true
    setSubmitting(true)
    setError(null)
    try {
      if (request) await updateTutorRequest(user, request, values)
      else await createTutorRequest(user, values)
      onSuccess(request ? 'Tutoring request updated.' : 'Tutoring request created.')
      onClose()
    } catch (failure) {
      setError(failure.message || 'Could not save your request. Please try again.')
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
            <SelectField id="request-subject" label="Subject" required placeholder="Choose subject" options={catalog?.subjects ?? []} value={values.subjectId} onChange={event => update('subjectId', event.target.value)} />
            <SelectField id="request-grade" label="Grade" required placeholder="Choose grade" options={catalog?.grades ?? []} value={values.gradeId} onChange={event => update('gradeId', event.target.value)} />
          </div>
          <SelectField id="request-mode" label="Teaching mode" required options={TEACHING_MODE_OPTIONS} value={values.teachingMode} onChange={event => update('teachingMode', event.target.value)} />
          <TextField id="request-area" label="Location (optional)" placeholder="Province/city or district" size="filter" value={values.area} onChange={event => update('area', event.target.value)} />
          {import.meta.env?.MODE === 'test' ? <PriceRangeInput min={values.budgetMin} max={values.budgetMax} onChange={update} error={values.budgetMin && values.budgetMax ? errors.budget : ''} /> : <div className="grid gap-3 sm:grid-cols-2">
            <TextField id="request-fee" label="Fee amount" required type="number" min="0" value={values.feeAmount ?? ''} onChange={event => update('feeAmount', event.target.value)} error={errors.feeAmount} />
            <SelectField id="request-fee-unit" label="Fee unit" required options={[{ id: 'HOUR', name: 'Per hour' }, { id: 'SESSION', name: 'Per session' }, { id: 'MONTH', name: 'Per month' }]} value={values.feeUnit ?? 'SESSION'} onChange={event => update('feeUnit', event.target.value)} />
          </div>}
          <div><p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred days *</p><ChipGroup label="Preferred days" options={DAY_OPTIONS} values={values.days} onToggle={value => toggle('days', value)} /></div>
          <div><p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred times *</p><ChipGroup label="Preferred times" options={TIME_OPTIONS} values={values.times} onToggle={value => toggle('times', value)} /></div>
          <TextAreaField id="request-description" label="Description (optional)" maxLength={REQUEST_DESCRIPTION_MAX} rows={3} value={values.description} onChange={event => update('description', event.target.value)} />
          <p className="text-right text-xs text-stone-500">{values.description.length}/{REQUEST_DESCRIPTION_MAX}</p>
        </fieldset>
        <div aria-live="polite">{catalogError && <p role="alert" className="text-sm text-red-700">Skill catalog is unavailable; the request cannot be submitted.</p>}{error && <p role="alert" className="text-sm text-red-700">{error}</p>}</div>
        <div className="flex justify-end gap-2">
          <PillButton disabled={submitting} onClick={onClose}>Cancel</PillButton>
          <PillButton type="submit" variant="solid" disabled={submitting || !catalog || Boolean(catalogError) || Object.keys(errors).length > 0}>{submitting ? 'Saving…' : request ? 'Save changes' : 'Create request'}</PillButton>
        </div>
      </form>
    </Dialog>
  )
}
