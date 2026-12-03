import { useState } from 'react'
import { Card, ConfirmDialog, PillButton, TextAreaField, TextField } from '@/shared/ui'
import { getFieldErrors, getProfileErrorMessage, serverFieldErrors, useCreateEducation, useDeleteEducation, useEducations, useUpdateEducation, validateEducationFields } from '@/entities/profile'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'
import { EDUCATION_LIMITS, EMPTY_EDUCATION, formatEducationYears, toEducationPayload, toEducationValues } from '@/features/edit-education/model/education'

// Educations of the signed-in user (Profile Service CRUD). No local copy is kept.
export function EducationSection() {
  const educations = useEducations()
  const create = useCreateEducation()
  const update = useUpdateEducation()
  const remove = useDeleteEducation()
  const [editing, setEditing] = useState(null) // null | 'new' | education id
  const [pendingDelete, setPendingDelete] = useState(null)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const items = educations.data ?? []
  const current = editing && editing !== 'new' ? items.find(item => item.id === editing) : null
  const busy = create.isPending || update.isPending || remove.isPending
  const open = id => { setEditing(id); setNotice(''); setError('') }
  const confirmDelete = () => {
    const target = pendingDelete
    setPendingDelete(null); setNotice(''); setError('')
    remove.mutate(target.id, { onSuccess: () => setNotice('Education removed.'), onError: failure => setError(getProfileErrorMessage(failure)) })
  }
  return <Card padding="compact" className="sm:p-5">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <h2 className="text-lg font-semibold text-stone-900">Education</h2>
      {!editing && educations.isSuccess && <PillButton className="min-h-11 px-5" disabled={busy} onClick={() => open('new')}>Add education</PillButton>}
    </div>
    {educations.isPending && <p role="status" className="mt-4 text-sm text-neutral-600">Loading education…</p>}
    {educations.isError && <div role="alert" className="mt-4 text-sm text-red-600"><p>{getProfileErrorMessage(educations.error)}</p><PillButton className="mt-3 min-h-11 px-5" onClick={() => educations.refetch()}>Try again</PillButton></div>}
    {educations.isSuccess && !items.length && editing !== 'new' && <p className="mt-4 text-sm text-neutral-600">No education added yet.</p>}
    {items.length > 0 && <ul className="mt-4 divide-y divide-stone-200">
      {items.map(item => editing === item.id ? <li key={item.id} className="py-4"><EducationForm key={item.id} initialValues={toEducationValues(current)} mutation={update} id={item.id} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); setNotice('Education updated.') }} /></li> : <li key={item.id} className="flex flex-col gap-3 py-4 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <p className="break-words font-medium text-stone-900">{item.institutionName}</p>
          {(item.degree || item.fieldOfStudy) && <p className="mt-1 break-words text-sm text-neutral-600">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p>}
          {formatEducationYears(item) && <p className="mt-1 text-xs text-neutral-500">{formatEducationYears(item)}</p>}
          {item.description && <p className="mt-2 whitespace-pre-wrap break-words text-sm text-stone-700">{item.description}</p>}
        </div>
        {!editing && <div className="flex shrink-0 gap-2">
          <PillButton className="min-h-11 px-4" disabled={busy} aria-label={`Edit education: ${item.institutionName}`} onClick={() => open(item.id)}>Edit</PillButton>
          <PillButton className="min-h-11 px-4" disabled={busy} aria-label={`Delete education: ${item.institutionName}`} onClick={() => setPendingDelete(item)}>Delete</PillButton>
        </div>}
      </li>)}
    </ul>}
    {editing === 'new' && <div className="mt-4"><EducationForm initialValues={EMPTY_EDUCATION} mutation={create} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); setNotice('Education added.') }} /></div>}
    {notice && <p role="status" className="mt-4 text-sm text-primary">{notice}</p>}
    {error && <p role="alert" className="mt-4 text-sm text-red-600">{error}</p>}
    <ConfirmDialog open={Boolean(pendingDelete)} title={`Delete ${pendingDelete?.institutionName ?? 'this education'}?`} confirmLabel="Delete" cancelLabel="Keep" onCancel={() => setPendingDelete(null)} onConfirm={confirmDelete} />
  </Card>
}

function EducationForm({ initialValues, mutation, id, onClose, onSaved }) {
  const [values, setValues] = useState(initialValues)
  const [badInput, setBadInput] = useState({})
  const [fieldErrors, setFieldErrors] = useState({})
  const [submitted, setSubmitted] = useState(false)
  const [error, setError] = useState('')
  const [cancel, setCancel] = useState(false)
  const [saved, setSaved] = useState(false)
  const dirty = !saved && JSON.stringify(values) !== JSON.stringify(initialValues)
  const blocker = useUnsavedNavigation(dirty)
  // After the first submit, errors follow the input (same behaviour as the Register form).
  const change = key => event => {
    const next = { ...values, [key]: event.target.value }
    const nextBad = event.target.validity?.badInput !== undefined ? { ...badInput, [key]: event.target.validity.badInput } : badInput
    setValues(next); setBadInput(nextBad)
    if (submitted) setFieldErrors(validateEducationFields(next, { badInput: nextBad }))
  }
  const field = (key, props) => ({ value: values[key], onChange: change(key), error: fieldErrors[key], ...props })
  return <form noValidate aria-label={id ? 'Edit education' : 'Add education'} aria-busy={mutation.isPending} className="space-y-4" onSubmit={event => {
    event.preventDefault()
    if (mutation.isPending) return
    setSubmitted(true); setError('')
    const errors = validateEducationFields(values, { badInput })
    setFieldErrors(errors)
    if (Object.keys(errors).length) { setError('Please fix the highlighted fields.'); return }
    const payload = toEducationPayload(values)
    mutation.mutate(id ? { id, patch: payload } : payload, {
      onSuccess: () => { setSaved(true); onSaved() },
      onError: failure => { setFieldErrors(serverFieldErrors(getFieldErrors(failure))); setError(getProfileErrorMessage(failure)) },
    })
  }}>
    <TextField id="education-institution" label="School or institution" required {...field('institutionName', { hint: `Up to ${EDUCATION_LIMITS.institutionName} characters.` })} />
    <div className="grid gap-4 sm:grid-cols-2">
      <TextField id="education-degree" label="Degree (optional)" {...field('degree')} />
      <TextField id="education-field" label="Field of study (optional)" {...field('fieldOfStudy')} />
      <TextField id="education-start" label="Start year (optional)" type="number" inputMode="numeric" min={EDUCATION_LIMITS.yearMin} max={EDUCATION_LIMITS.yearMax} step="1" {...field('startYear')} />
      <TextField id="education-end" label="End year (optional)" type="number" inputMode="numeric" min={EDUCATION_LIMITS.yearMin} max={EDUCATION_LIMITS.yearMax} step="1" {...field('endYear')} />
    </div>
    <TextAreaField id="education-description" label="Description (optional)" {...field('description')} />
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-3 border-t border-stone-200 pt-4">
      <PillButton className="min-h-11 px-5" type="submit" variant="solid" disabled={mutation.isPending}>{mutation.isPending ? 'Saving…' : 'Save education'}</PillButton>
      <PillButton className="min-h-11 px-5" disabled={mutation.isPending} onClick={() => dirty ? setCancel(true) : onClose()}>Cancel</PillButton>
    </div>
    <ConfirmDialog open={cancel || blocker.state === 'blocked'} title="Discard unsaved education changes?" confirmLabel="Discard" cancelLabel="Keep editing"
      onCancel={() => { setCancel(false); blocker.reset?.() }} onConfirm={() => { if (blocker.state === 'blocked') blocker.proceed(); else onClose() }} />
    {blocker.guard}
  </form>
}
