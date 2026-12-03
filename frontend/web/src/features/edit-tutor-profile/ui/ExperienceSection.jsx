import { ProfileItem, ProfileAddButton, ProfileIconButton } from '@/shared/ui'
import { useState } from 'react'
import { ConfirmDialog, ProfileButton, TextAreaField, TextField } from '@/shared/ui'
import { getFieldErrors, getTutorProfileErrorMessage, serverFieldErrors, useTutorProfileMutation } from '@/entities/profile'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'
import { EMPTY_EXPERIENCE, formatExperienceDates, toExperiencePayload, toExperienceValues, validateExperience } from '@/features/edit-tutor-profile/model/tutorProfile'
import { QueryNotice, TutorSection } from '@/features/edit-tutor-profile/ui/TutorSection'

// Teaching / work experience (Profile Service /tutor/experiences CRUD). The list comes from
// GET /profiles/me (`tutor.experiences`); nothing is kept locally.
export function ExperienceSection({ tutor }) {
  const create = useTutorProfileMutation('createExperience')
  const update = useTutorProfileMutation('updateExperience')
  const remove = useTutorProfileMutation('deleteExperience')
  const [editing, setEditing] = useState(null)
  const [pendingDelete, setPendingDelete] = useState(null)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const items = tutor?.experiences ?? []
  const busy = create.isPending || update.isPending || remove.isPending
  const open = id => { setEditing(id); setNotice(''); setError('') }
  async function confirmDelete() {
    const target = pendingDelete
    setPendingDelete(null); setNotice(''); setError('')
    try { await remove.mutateAsync(target.id); setNotice('Experience removed.') } catch (failure) { setError(getTutorProfileErrorMessage(failure)) }
  }
  return <TutorSection title="Experience" action={tutor && !editing ? <ProfileAddButton disabled={busy} onClick={() => open('new')}>Add experience</ProfileAddButton> : null}>
    {!tutor ? <p className="text-sm text-stone-500">Create your tutor profile first.</p> : <>
      {!items.length && editing !== 'new' && <p className="text-sm text-stone-500">No experience added yet.</p>}
      {items.length > 0 && <ul className="divide-y divide-stone-200">{items.map(item => editing === item.id
        ? <li key={item.id} className="py-3"><ExperienceForm id={item.id} initialValues={toExperienceValues(item)} mutation={update} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); setNotice('Experience updated.') }} /></li>
        : <ProfileItem key={item.id} data-experience-id={item.id}>
          <div className="min-w-0 text-sm">
            <p className="break-words font-medium text-stone-900">{item.title || 'Untitled experience'}</p>
            {item.organization && <p className="mt-1 break-words text-stone-600">{item.organization}</p>}
            {formatExperienceDates(item) && <p className="mt-1 text-xs text-stone-500">{formatExperienceDates(item)}</p>}
            {item.description && <p className="mt-2 whitespace-pre-wrap break-words text-stone-700">{item.description}</p>}
          </div>
          {!editing && <div className="flex shrink-0 gap-2">
            <ProfileIconButton disabled={busy} aria-label={`Edit experience: ${item.title}`} onClick={() => open(item.id)}>Edit</ProfileIconButton>
            <ProfileIconButton disabled={busy} aria-label={`Delete experience: ${item.title}`} onClick={() => setPendingDelete(item)}>Delete</ProfileIconButton>
          </div>}
        </ProfileItem>)}</ul>}
      {editing === 'new' && <ExperienceForm initialValues={EMPTY_EXPERIENCE} mutation={create} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); setNotice('Experience added.') }} />}
    </>}
    <QueryNotice notice={notice} error={error} />
    <ConfirmDialog buttonComponent={ProfileButton} open={Boolean(pendingDelete)} title={`Delete ${pendingDelete?.title || 'this experience'}?`} confirmLabel="Delete" cancelLabel="Keep" onCancel={() => setPendingDelete(null)} onConfirm={confirmDelete} />
  </TutorSection>
}

function ExperienceForm({ id, initialValues, mutation, onClose, onSaved }) {
  const [values, setValues] = useState(initialValues)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [cancel, setCancel] = useState(false)
  const [saved, setSaved] = useState(false)
  const dirty = !saved && JSON.stringify(values) !== JSON.stringify(initialValues)
  const blocker = useUnsavedNavigation(dirty)
  const field = key => ({ value: values[key], error: errors[key], onChange: event => setValues(current => ({ ...current, [key]: event.target.value })) })
  async function submit(event) {
    event.preventDefault()
    if (mutation.isPending) return
    const found = validateExperience(values)
    setErrors(found); setError('')
    if (Object.keys(found).length) return setError('Please fix the highlighted fields.')
    const payload = toExperiencePayload(values)
    try {
      await mutation.mutateAsync(id ? { id, patch: payload } : payload)
      setSaved(true); onSaved()
    } catch (failure) {
      setErrors(serverFieldErrors(getFieldErrors(failure)))
      setError(getTutorProfileErrorMessage(failure))
    }
  }
  return <form noValidate aria-label={id ? 'Edit experience' : 'Add experience'} aria-busy={mutation.isPending} onSubmit={submit} className="space-y-4 pt-2">
    <fieldset disabled={mutation.isPending} className="space-y-4">
      <TextField id="experience-title" label="Title" required placeholder="e.g. Math tutor" {...field('title')} />
      <TextField id="experience-organization" label="Organization (optional)" {...field('organization')} />
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField id="experience-start" label="Start date (optional)" type="date" {...field('startDate')} />
        <TextField id="experience-end" label="End date (optional)" type="date" hint="Leave empty if you still work here." {...field('endDate')} />
      </div>
      <TextAreaField id="experience-description" label="Description (optional)" {...field('description')} />
    </fieldset>
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-2 border-t border-stone-200 pt-4">
      <ProfileButton type="submit" variant="solid" disabled={mutation.isPending}>{mutation.isPending ? 'Saving…' : 'Save experience'}</ProfileButton>
      <ProfileButton disabled={mutation.isPending} onClick={() => (dirty ? setCancel(true) : onClose())}>Cancel</ProfileButton>
    </div>
    <ConfirmDialog buttonComponent={ProfileButton} open={cancel || blocker.state === 'blocked'} title="Discard unsaved experience changes?" confirmLabel="Discard" cancelLabel="Keep editing"
      onCancel={() => { setCancel(false); blocker.reset?.() }} onConfirm={() => { if (blocker.state === 'blocked') blocker.proceed(); else onClose() }} />
    {blocker.guard}
  </form>
}
