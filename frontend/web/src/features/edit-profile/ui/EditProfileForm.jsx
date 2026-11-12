import { useState } from 'react'
import { TextField, TextAreaField, PillButton, ConfirmDialog } from '@/shared/ui'
import { saveMockPersonalProfile } from '@/entities/onboarding'
import { useUnsavedNavigation } from '@/shared/model/useUnsavedNavigation'

export function EditProfileForm({ initialValues, onClose, onSaved, saveProfile = saveMockPersonalProfile, backendFields = false }) {
  const [values, setValues] = useState(initialValues)
  const [error, setError] = useState('')
  const [cancel, setCancel] = useState(false)
  const [saved, setSaved] = useState(false)
  const dirty = !saved && JSON.stringify(values) !== JSON.stringify(initialValues)
  const blocker = useUnsavedNavigation(dirty)
  const change = key => event => setValues(current => ({ ...current, [key]: event.target.value }))
  return <form onSubmit={async event => {
    event.preventDefault()
    try {
      const result = await saveProfile(values)
      if (!result) { setError('Enter a name (max 100 characters), a valid optional phone number, location (max 100), and bio (max 500).'); return }
      setSaved(true); onSaved()
    } catch (failure) {
      setError(failure?.response?.data?.detail || failure?.message || 'Could not update your profile. Please try again.')
    }
  }} className="mt-5 space-y-4">
    <TextField id="profile-name" label="Full name" required maxLength={100} value={values.fullName} onChange={change('fullName')} />
    {!backendFields && <TextField id="profile-phone" label="Phone number (optional)" type="tel" maxLength={25} value={values.phone} onChange={change('phone')} />}
    {!backendFields && <TextField id="profile-location" label="Location (optional)" maxLength={100} value={values.location} onChange={change('location')} />}
    <TextAreaField id="profile-bio" label="About me (optional)" maxLength={500} value={values.bio} onChange={change('bio')} />
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-3 border-t border-stone-200 pt-4"><PillButton className="min-h-11 px-5" type="submit" variant="solid">Save Profile</PillButton><PillButton className="min-h-11 px-5" onClick={() => dirty ? setCancel(true) : onClose()}>Cancel</PillButton></div>
    <ConfirmDialog open={cancel || blocker.state === 'blocked'} title="Discard unsaved profile changes?" confirmLabel="Discard" cancelLabel="Keep editing"
      onCancel={() => { setCancel(false); blocker.reset?.() }} onConfirm={() => { if (blocker.state === 'blocked') blocker.proceed(); else onClose() }} />
  </form>
}
