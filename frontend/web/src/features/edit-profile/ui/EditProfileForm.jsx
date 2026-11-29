import { useState } from 'react'
import { TextField, TextAreaField, PillButton, ConfirmDialog, SelectField } from '@/shared/ui'
import { getFieldErrors, getProfileErrorMessage, serverFieldErrors, toLocationOptions, toPersonalPatch, useLocations, useUpdateMyProfile, validatePersonalFields } from '@/entities/profile'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'

// Personal information → PATCH /api/v1/profiles/me (fullName, bio, locationId).
// Phone is not part of the Profile contract (BE-013): shown disabled and never saved.
export const UNSUPPORTED_FIELD_HINT = 'Not supported yet — this field is not saved.'

export function EditProfileForm({ initialValues, onClose, onSaved }) {
  const [values, setValues] = useState(initialValues)
  const [fieldErrors, setFieldErrors] = useState({})
  const [submitted, setSubmitted] = useState(false)
  const [error, setError] = useState('')
  const [cancel, setCancel] = useState(false)
  const update = useUpdateMyProfile()
  const locations = useLocations()
  const options = toLocationOptions(locations.data)
  const locationIds = locations.isSuccess ? options.map(option => option.id) : undefined
  const saved = update.isSuccess
  const dirty = !saved && JSON.stringify(values) !== JSON.stringify(initialValues)
  const blocker = useUnsavedNavigation(dirty)
  // After the first submit, errors follow the input (same behaviour as the Register form).
  const change = key => event => {
    const next = { ...values, [key]: event.target.value }
    setValues(next)
    if (submitted) setFieldErrors(validatePersonalFields(next, { locationIds }))
  }
  return <form noValidate onSubmit={event => {
    event.preventDefault()
    if (update.isPending) return
    setSubmitted(true); setError('')
    const errors = validatePersonalFields(values, { locationIds })
    setFieldErrors(errors)
    if (Object.keys(errors).length) { setError('Please fix the highlighted fields.'); return }
    update.mutate(toPersonalPatch(values), {
      onSuccess: () => onSaved(),
      onError: failure => { setFieldErrors(serverFieldErrors(getFieldErrors(failure))); setError(getProfileErrorMessage(failure)) },
    })
  }} className="mt-5 space-y-4" aria-busy={update.isPending}>
    <TextField id="profile-name" label="Full name" required value={values.fullName} onChange={change('fullName')} error={fieldErrors.fullName} hint="Up to 150 characters." />
    <TextField id="profile-phone" label="Phone number (optional)" type="tel" value="" disabled hint={UNSUPPORTED_FIELD_HINT} readOnly />
    <SelectField id="profile-location" label="Location (optional)" value={values.locationId} onChange={change('locationId')} disabled={locations.isPending} error={fieldErrors.locationId}
      placeholder={locations.isPending ? 'Loading locations…' : locations.isError ? 'Locations unavailable' : 'Select area'} options={options} />
    {locations.isError && <p role="alert" className="text-xs text-red-600">{getProfileErrorMessage(locations.error)}</p>}
    <TextAreaField id="profile-bio" label="About me (optional)" value={values.bio} onChange={change('bio')} error={fieldErrors.bio} hint="Up to 500 characters." />
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-3 border-t border-stone-200 pt-4"><PillButton className="min-h-11 px-5" type="submit" variant="solid" disabled={update.isPending}>{update.isPending ? 'Saving…' : 'Save Profile'}</PillButton><PillButton className="min-h-11 px-5" disabled={update.isPending} onClick={() => dirty ? setCancel(true) : onClose()}>Cancel</PillButton></div>
    <ConfirmDialog open={cancel || blocker.state === 'blocked'} title="Discard unsaved profile changes?" confirmLabel="Discard" cancelLabel="Keep editing"
      onCancel={() => { setCancel(false); blocker.reset?.() }} onConfirm={() => { if (blocker.state === 'blocked') blocker.proceed(); else onClose() }} />
    {blocker.guard}
  </form>
}
