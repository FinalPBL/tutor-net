import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { SUBJECTS, GRADES, TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { tokenStore } from '@/shared/api'
import { getActiveGrades, getActiveSubjects } from '@/entities/skill'
import { ROUTES } from '@/shared/config'
import { Dialog, PillButton, SelectField, TextField, TextAreaField } from '@/shared/ui'
import { toggleSelection } from '@/shared/model'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { LOCATION_OPTIONS, DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { PriceRangeInput } from '@/features/opportunity-filter/ui/PriceRangeInput'
import { INITIAL_REQUEST, REQUEST_DESCRIPTION_MAX, QUOTA_EXCEEDED } from '@/features/create-tutor-request/model/constants'
import { validateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { createTutorRequest } from '@/features/create-tutor-request/model/createTutorRequest'
import { getCatalogOptions, retryCatalogQueries } from '@/features/create-tutor-request/model/catalog'

export function CreateTutorRequestModal({ user, onClose, onSuccess }) {
  const [values, setValues] = useState(INITIAL_REQUEST)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState(null)
  const locked = useRef(false)
  const authenticated = Boolean(tokenStore.access)
  const subjectQuery = useQuery({ queryKey: ['skill-catalog', 'subjects'], queryFn: getActiveSubjects, enabled: authenticated })
  const gradeQuery = useQuery({ queryKey: ['skill-catalog', 'grades'], queryFn: getActiveGrades, enabled: authenticated })
  const subjects = authenticated ? subjectQuery.data ?? [] : SUBJECTS
  const grades = authenticated ? gradeQuery.data ?? [] : GRADES
  const subjectOptions = authenticated ? getCatalogOptions(subjects) : subjects
  const gradeOptions = authenticated ? getCatalogOptions(grades) : grades
  const catalogLoading = authenticated && (subjectQuery.isLoading || gradeQuery.isLoading)
  const catalogError = authenticated && (subjectQuery.isError || gradeQuery.isError)
  const catalogEmpty = authenticated && !catalogLoading && !catalogError && (!subjects.length || !grades.length)
  const creationBlocked = authenticated
  const errors = validateTutorRequest(values, { subjects: subjectOptions, grades: gradeOptions, requireActiveCatalog: authenticated })
  const catalogReady = !authenticated || (!catalogLoading && !catalogError && !catalogEmpty)
  const update = (key, value) => setValues(current => ({ ...current, [key]: value }))
  const toggle = (key, value) => setValues(current => ({ ...current, [key]: toggleSelection(current[key], value) }))
  async function submit(event) {
    event.preventDefault()
    if (locked.current || !catalogReady || creationBlocked || Object.keys(errors).length) return
    locked.current = true
    setSubmitting(true)
    setError(null)
    try {
      await createTutorRequest(user, values, { subjects: subjectOptions, grades: gradeOptions, requireActiveCatalog: authenticated })
      onSuccess('Tutoring request created.')
      onClose()
    } catch (failure) {
      setError({ message: failure.message || 'Could not create your request. Please try again.', quota: failure.code === QUOTA_EXCEEDED })
    } finally {
      locked.current = false
      setSubmitting(false)
    }
  }
  const retryCatalog = async () => {
    try {
      await retryCatalogQueries(subjectQuery, gradeQuery)
    } catch {
      setError({ message: 'Could not reload subjects or grades. Please try again.', quota: false })
    }
  }
  return (
    <Dialog open title="Create tutor request" onClose={onClose} busy={submitting}>
      <form onSubmit={submit} className="space-y-4">
        <fieldset disabled={submitting || catalogLoading || catalogError || catalogEmpty} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <SelectField id="request-subject" label="Subject" required placeholder={catalogLoading ? 'Loading subjects…' : 'Choose subject'} options={subjectOptions} value={values.subjectId} onChange={event => update('subjectId', event.target.value)} />
            <SelectField id="request-grade" label="Grade" required placeholder={catalogLoading ? 'Loading grades…' : 'Choose grade'} options={gradeOptions} value={values.gradeId} onChange={event => update('gradeId', event.target.value)} />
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
        <div aria-live="polite">
          {catalogLoading && <p role="status" className="text-sm text-neutral-600">Loading active subjects and grades…</p>}
          {catalogError && <p role="alert" className="text-sm text-red-700">Could not load subjects or grades. <button type="button" className="font-semibold underline" onClick={retryCatalog}>Retry</button></p>}
          {catalogEmpty && <p role="alert" className="text-sm text-red-700">No active subjects or grades are available. <button type="button" className="font-semibold underline" onClick={retryCatalog}>Retry</button></p>}
          {creationBlocked && !catalogLoading && !catalogError && <p role="alert" className="text-sm text-amber-800">Request creation is blocked until the approved Marketplace fee, description, and teaching-mode semantics are resolved.</p>}
          {error && <p role="alert" className="text-sm text-red-700">{error.message} {error.quota && <Link to={ROUTES.upgrade} className="font-semibold text-primary underline">Upgrade</Link>}</p>}
        </div>
        <div className="flex justify-end gap-2">
          <PillButton disabled={submitting} onClick={onClose}>Cancel</PillButton>
          <PillButton type="submit" variant="solid" disabled={submitting || !catalogReady || creationBlocked || Object.keys(errors).length > 0}>{submitting ? 'Creating…' : 'Create request'}</PillButton>
        </div>
      </form>
    </Dialog>
  )
}
