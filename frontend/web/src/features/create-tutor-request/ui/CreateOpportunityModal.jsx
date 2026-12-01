import { useId, useMemo, useRef, useState } from 'react'
import { TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { Dialog, PillButton, SelectField, TextField, TextAreaField } from '@/shared/ui'
import { toggleSelection } from '@/shared/model'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { useGrades, useSubjects } from '@/entities/skill'
import { hasLearnerRole, useSessionRoles } from '@/entities/session'
import {
  getCreateOpportunityErrorMessage, getUpdateOpportunityErrorMessage, isAbortedRequest, mapOpportunityFieldErrors, teachingModeFields,
  toCreateOpportunityRequest, toUpdateOpportunityRequest, useCreateOpportunity, useUpdateOpportunity,
} from '@/entities/opportunity'
import { formatPreferredTimes } from '@/shared/utils'
import { REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { FEE_UNIT_OPTIONS, OPPORTUNITY_FORM_FIELDS, OPPORTUNITY_FORM_INITIAL, OPPORTUNITY_FORM_LIMITS, toOpportunityFormValues, validateOpportunityForm } from '@/features/create-tutor-request/model/opportunityForm'

const EMPTY = []

function catalogState(query, noun) {
  if (query.isPending) return { placeholder: `Loading ${noun}…`, disabled: true, message: null }
  if (query.isError) return { placeholder: `${noun[0].toUpperCase()}${noun.slice(1)} unavailable`, disabled: true, message: `Could not load ${noun}.` }
  if (!query.data.length) return { placeholder: `No ${noun} available`, disabled: true, message: `No ${noun} are available yet. Please try again later.` }
  return { placeholder: `Choose ${noun.replace(/s$/, '')}`, disabled: false, message: null }
}

function Counter({ value, max }) {
  const length = value.trim().length
  return <p className={`mt-1 text-right text-xs ${length > max ? 'text-red-600' : 'text-stone-500'}`} aria-hidden="true">{length}/{max}</p>
}

// Only accounts whose Identity token carries the Learner role get the form (the Backend answers
// 403 to anyone else anyway). Others see why, without any request being prepared or sent.
export function CreateOpportunityModal({ onClose, onSuccess }) {
  const roles = useSessionRoles()
  if (!hasLearnerRole(roles)) {
    return (
      <Dialog open title="Create tutor request" onClose={onClose}>
        <p role="alert" className="text-sm text-stone-700">Only accounts with the Learner role can post tutoring requests.</p>
        <div className="mt-4 flex justify-end"><PillButton onClick={onClose}>Close</PillButton></div>
      </Dialog>
    )
  }
  return <OpportunityForm onClose={onClose} onSuccess={onSuccess} />
}

// Edit Request (PUT /api/v1/opportunities/{id}) for the owner of an OPEN request. Same form and
// rules as create; the Backend still checks ownership and state (403 / 409).
export function EditOpportunityModal({ opportunity, onClose, onSuccess }) {
  const roles = useSessionRoles()
  if (!hasLearnerRole(roles)) {
    return (
      <Dialog open title="Edit tutor request" onClose={onClose}>
        <p role="alert" className="text-sm text-stone-700">Only accounts with the Learner role can edit tutoring requests.</p>
        <div className="mt-4 flex justify-end"><PillButton onClick={onClose}>Close</PillButton></div>
      </Dialog>
    )
  }
  return <OpportunityForm opportunity={opportunity} onClose={onClose} onSuccess={onSuccess} />
}

// Create or edit a Tutor Request against the real Marketplace API. Subject and grade come from the
// Skill catalog; the request is sent only when every field passes the contract rules.
function OpportunityForm({ opportunity = null, onClose, onSuccess }) {
  const formId = useId()
  const editing = Boolean(opportunity)
  const subjects = useSubjects()
  const grades = useGrades()
  const create = useCreateOpportunity()
  const save = useUpdateOpportunity()
  const mutation = editing ? save : create
  const [initial] = useState(() => (editing ? toOpportunityFormValues(opportunity, REQUEST_TIME_RANGES) : { values: OPPORTUNITY_FORM_INITIAL, windowsFit: true }))
  const [values, setValues] = useState(initial.values)
  // Stored windows the day × time chips cannot show stay unchanged until the user picks new ones.
  const keepWindows = editing && !initial.windowsFit && !values.days.length && !values.times.length
  // When editing, subject and grade are checked from the start (a retired catalog entry must be replaced).
  const [touched, setTouched] = useState(() => (editing ? { subjectId: true, gradeId: true } : {}))
  const [submitted, setSubmitted] = useState(false)
  const [serverErrors, setServerErrors] = useState({})
  const [failure, setFailure] = useState(null)
  const locked = useRef(false)

  const catalog = { subjects: subjects.data ?? EMPTY, grades: grades.data ?? EMPTY }
  const errors = useMemo(() => {
    const next = validateOpportunityForm(values, catalog)
    if (keepWindows) { delete next.days; delete next.times }
    return next
  }, [values, catalog.subjects, catalog.grades, keepWindows]) // eslint-disable-line react-hooks/exhaustive-deps
  const shown = field => serverErrors[field] ?? ((submitted || touched[field]) ? errors[field] : undefined)
  const fields = teachingModeFields(values.teachingMode)
  const busy = mutation.isPending
  const title = editing ? 'Edit tutor request' : 'Create tutor request'
  const subjectState = catalogState(subjects, 'subjects')
  const gradeState = catalogState(grades, 'grades')
  const catalogReady = !subjectState.disabled && !gradeState.disabled

  const touch = field => setTouched(current => (current[field] ? current : { ...current, [field]: true }))
  const clearServer = (...keys) => setServerErrors(current => {
    if (!keys.some(key => key in current)) return current
    const next = { ...current }
    for (const key of keys) delete next[key]
    return next
  })
  const update = (field, value) => {
    setValues(current => ({ ...current, [field]: value }))
    clearServer(field)
  }
  const toggle = (field, value) => {
    setValues(current => ({ ...current, [field]: toggleSelection(current[field], value) }))
    touch(field)
    clearServer(field)
  }

  async function submit(event) {
    event.preventDefault()
    setSubmitted(true)
    if (locked.current || busy) return
    if (Object.keys(errors).length || !catalogReady) {
      const first = OPPORTUNITY_FORM_FIELDS.find(field => errors[field])
      event.currentTarget.querySelector(`[data-field="${first}"] input, [data-field="${first}"] select, [data-field="${first}"] textarea, [data-field="${first}"] button`)?.focus()
      return
    }
    locked.current = true
    setFailure(null)
    setServerErrors({})
    try {
      if (editing) {
        const body = toUpdateOpportunityRequest(values, opportunity, { timeRanges: REQUEST_TIME_RANGES, timePreferences: keepWindows ? opportunity.timePreferences : undefined })
        const saved = await save.mutateAsync({ id: opportunity.id, body })
        onSuccess?.(`Tutoring request "${saved.title}" updated.`, saved)
      } else {
        const created = await create.mutateAsync(toCreateOpportunityRequest(values, { timeRanges: REQUEST_TIME_RANGES }))
        onSuccess?.(`Tutoring request "${created.title}" posted.`, created)
      }
      onClose()
    } catch (error) {
      if (isAbortedRequest(error)) return
      setServerErrors(mapOpportunityFieldErrors(error).formErrors)
      setFailure(editing ? getUpdateOpportunityErrorMessage(error) : getCreateOpportunityErrorMessage(error))
    } finally {
      locked.current = false
    }
  }

  return (
    // Header and actions stay visible; only the fields scroll (short viewports, Safari).
    <Dialog open title={title} onClose={onClose} busy={busy} footer={<>
      <div aria-live="polite">{failure && <p role="alert" className="mb-2 text-sm text-red-700">{failure}</p>}</div>
      <div className="flex justify-end gap-2">
        <PillButton disabled={busy} onClick={onClose}>Cancel</PillButton>
        <PillButton type="submit" form={formId} variant="solid" disabled={busy || !catalogReady} aria-disabled={busy || !catalogReady}>{busy ? (editing ? 'Saving…' : 'Posting…') : (editing ? 'Save changes' : 'Create request')}</PillButton>
      </div>
    </>}>
      <form id={formId} onSubmit={submit} noValidate className="space-y-4 px-0.5 pb-1">
        <fieldset disabled={busy} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div data-field="subjectId">
              <SelectField id="request-subject" label="Subject" required placeholder={subjectState.placeholder} options={catalog.subjects} disabled={subjectState.disabled} value={values.subjectId} onChange={event => { update('subjectId', event.target.value); touch('subjectId') }} onBlur={() => touch('subjectId')} error={shown('subjectId')} />
            </div>
            <div data-field="gradeId">
              <SelectField id="request-grade" label="Grade" required placeholder={gradeState.placeholder} options={catalog.grades} disabled={gradeState.disabled} value={values.gradeId} onChange={event => { update('gradeId', event.target.value); touch('gradeId') }} onBlur={() => touch('gradeId')} error={shown('gradeId')} />
            </div>
          </div>
          {(subjectState.message || gradeState.message) && (
            <div role="alert" className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900">
              <span>{[subjectState.message, gradeState.message].filter(Boolean).join(' ')}</span>
              {(subjects.isError || grades.isError || !subjects.data?.length || !grades.data?.length) && (
                <PillButton onClick={() => { if (!subjects.isPending) subjects.refetch(); if (!grades.isPending) grades.refetch() }}>Try again</PillButton>
              )}
            </div>
          )}
          <div data-field="title">
            <TextField id="request-title" label="Title" required placeholder="e.g. Grade 10 Math exam preparation" value={values.title} maxLength={OPPORTUNITY_FORM_LIMITS.title} onChange={event => update('title', event.target.value)} onBlur={() => touch('title')} error={shown('title')} />
            <Counter value={values.title} max={OPPORTUNITY_FORM_LIMITS.title} />
          </div>
          <div data-field="teachingMode">
            <SelectField id="request-mode" label="Teaching mode" required options={TEACHING_MODE_OPTIONS} value={values.teachingMode} onChange={event => { update('teachingMode', event.target.value); touch('teachingMode') }} error={shown('teachingMode')} />
          </div>
          {fields.location && (
            <div className="grid gap-3 sm:grid-cols-2">
              <div data-field="province"><TextField id="request-province" label="Province or city (optional)" placeholder="e.g. Hà Nội" size="filter" maxLength={OPPORTUNITY_FORM_LIMITS.province} value={values.province} onChange={event => update('province', event.target.value)} onBlur={() => touch('province')} error={shown('province')} /></div>
              <div data-field="district"><TextField id="request-district" label="District (optional)" placeholder="e.g. Cầu Giấy" size="filter" maxLength={OPPORTUNITY_FORM_LIMITS.district} value={values.district} onChange={event => update('district', event.target.value)} onBlur={() => touch('district')} error={shown('district')} /></div>
            </div>
          )}
          {fields.platform && (
            <div data-field="onlinePlatform"><TextField id="request-platform" label="Online platform (optional)" placeholder="e.g. Google Meet" size="filter" maxLength={OPPORTUNITY_FORM_LIMITS.onlinePlatform} value={values.onlinePlatform} onChange={event => update('onlinePlatform', event.target.value)} onBlur={() => touch('onlinePlatform')} error={shown('onlinePlatform')} /></div>
          )}
          <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,12rem)]">
            <div data-field="feeAmount"><TextField id="request-fee" label="Tuition fee (VND, optional)" placeholder="e.g. 200000" size="filter" inputMode="decimal" value={values.feeAmount} onChange={event => update('feeAmount', event.target.value)} onBlur={() => touch('feeAmount')} error={shown('feeAmount')} /></div>
            <div data-field="feeUnit"><SelectField id="request-fee-unit" label="Charged" placeholder="Choose" options={FEE_UNIT_OPTIONS} value={values.feeUnit} onChange={event => { update('feeUnit', event.target.value); touch('feeUnit') }} error={shown('feeUnit')} /></div>
          </div>
          <label className="-mt-1 flex items-center gap-2 text-sm text-stone-700"><input type="checkbox" className="size-4 accent-primary" checked={values.feeNegotiable} onChange={event => update('feeNegotiable', event.target.checked)} />The fee is negotiable</label>
          <div data-field="days">
            <p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred days *</p>
            <ChipGroup label="Preferred days" options={DAY_OPTIONS} values={values.days} onToggle={value => toggle('days', value)} />
            {shown('days') && <p className="mt-1.5 text-xs text-red-600">{shown('days')}</p>}
          </div>
          <div data-field="times">
            <p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Preferred times *</p>
            <ChipGroup label="Preferred times" options={TIME_OPTIONS} values={values.times} onToggle={value => toggle('times', value)} />
            {shown('times') && <p className="mt-1.5 text-xs text-red-600">{shown('times')}</p>}
            {keepWindows && <p className="mt-1.5 text-xs text-stone-500">{opportunity.timePreferences.length ? `Current times (${formatPreferredTimes(opportunity.timePreferences)}) stay unchanged unless you choose new days and times.` : 'No preferred times are saved. Choose days and times to add them.'}</p>}
          </div>
          <div data-field="description">
            <TextAreaField id="request-description" label="Description" required rows={3} maxLength={OPPORTUNITY_FORM_LIMITS.description} value={values.description} onChange={event => update('description', event.target.value)} onBlur={() => touch('description')} error={shown('description')} />
            <Counter value={values.description} max={OPPORTUNITY_FORM_LIMITS.description} />
          </div>
        </fieldset>
      </form>
    </Dialog>
  )
}
