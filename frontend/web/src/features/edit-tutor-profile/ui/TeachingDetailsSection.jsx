import { useState } from 'react'
import { Chip, ProfileButton, TextField } from '@/shared/ui'
import { TEACHING_MODES, TEACHING_MODE_OPTIONS } from '@/shared/constants'
import { formatLocation, getFieldErrors, getTutorProfileErrorMessage, serverFieldErrors, useLocations, useTutorProfileMutation } from '@/entities/profile'
import { MAX_EXPERIENCE_YEARS, formatApiTeachingMode, formatTeachingAreas, fromApiTeachingMode, toApiTeachingMode, validateTeachingDetails } from '@/features/edit-tutor-profile/model/tutorProfile'
import { TutorSection, TutorFields } from '@/features/edit-tutor-profile/ui/TutorSection'

// Years of experience + teaching mode (PATCH /profiles/me `tutor`, which also creates the tutor
// extension) and teaching areas (PUT /tutor/teaching-areas with Location ids). Online-only tutors
// teach in no area, so switching to Online clears the areas.
export function TeachingDetailsSection({ tutor }) {
  const [editing, setEditing] = useState(!tutor)
  const [notice, setNotice] = useState('')
  const view = tutor ? <TutorFields fields={[
    ['Years of experience', tutor.experienceYears == null ? '' : `${tutor.experienceYears} ${tutor.experienceYears === 1 ? 'year' : 'years'}`],
    ['Teaching mode', formatApiTeachingMode(tutor.teachingMode)],
    ['Teaching areas', fromApiTeachingMode(tutor.teachingMode) === TEACHING_MODES.ONLINE ? 'Online only' : formatTeachingAreas(tutor.teachingAreas)],
  ]} /> : null
  return <TutorSection title="Teaching information" action={tutor && !editing ? <ProfileButton onClick={() => { setEditing(true); setNotice('') }}>Edit</ProfileButton> : null}>
    {!tutor && <p className="mb-3 text-sm text-stone-600">Start your tutor profile with your teaching experience and mode. Experience, certificates and rates can be added after that.</p>}
    {editing ? <TeachingDetailsForm tutor={tutor} onClose={tutor ? () => setEditing(false) : null} onSaved={() => { setEditing(false); setNotice(tutor ? 'Teaching information updated.' : 'Tutor profile created.') }} /> : view}
    {notice && <p role="status" className="mt-3 text-sm text-primary">{notice}</p>}
  </TutorSection>
}

function TeachingDetailsForm({ tutor, onClose, onSaved }) {
  const update = useTutorProfileMutation('updateTutor')
  const saveAreas = useTutorProfileMutation('setTeachingAreas')
  const locations = useLocations()
  const initialAreas = (tutor?.teachingAreas ?? []).map(area => area.id)
  const [values, setValues] = useState({ experienceYears: tutor?.experienceYears ?? '', teachingMode: fromApiTeachingMode(tutor?.teachingMode) || TEACHING_MODES.ONLINE, areas: initialAreas })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const busy = update.isPending || saveAreas.isPending
  const online = values.teachingMode === TEACHING_MODES.ONLINE
  const toggleArea = id => setValues(current => ({ ...current, areas: current.areas.includes(id) ? current.areas.filter(item => item !== id) : [...current.areas, id] }))

  async function submit(event) {
    event.preventDefault()
    if (busy) return
    const found = validateTeachingDetails(values)
    setErrors(found); setError('')
    if (Object.keys(found).length) return setError('Please fix the highlighted fields.')
    const areas = online ? [] : values.areas
    try {
      await update.mutateAsync({ experienceYears: Number(values.experienceYears), teachingMode: toApiTeachingMode(values.teachingMode) })
      const changed = areas.length !== initialAreas.length || areas.some(id => !initialAreas.includes(id))
      if (changed) await saveAreas.mutateAsync(areas)
      onSaved()
    } catch (failure) {
      const fields = serverFieldErrors(getFieldErrors(failure))
      setErrors({ experienceYears: fields['tutor.experienceYears'] ?? fields.experienceYears, teachingMode: fields['tutor.teachingMode'] ?? fields.teachingMode })
      setError(getTutorProfileErrorMessage(failure))
    }
  }
  const options = (locations.data?.items ?? []).map(item => ({ id: item.id, name: formatLocation(item) || 'Unnamed location' }))
  return <form noValidate aria-label="Teaching information" aria-busy={busy} onSubmit={submit} className="space-y-4">
    <fieldset disabled={busy} className="space-y-4">
      <TextField id="tutor-experience-years" label="Years of experience" type="number" inputMode="numeric" min={0} max={MAX_EXPERIENCE_YEARS} step="1" required value={values.experienceYears} error={errors.experienceYears} onChange={event => setValues(current => ({ ...current, experienceYears: event.target.value }))} />
      <div>
        <p id="tutor-mode-label" className="mb-2 block text-sm font-medium">Teaching mode <span className="text-red-600">*</span></p>
        <div role="group" aria-labelledby="tutor-mode-label" className="grid grid-cols-3 gap-2">{TEACHING_MODE_OPTIONS.map(mode => <button key={mode.id} type="button" aria-pressed={values.teachingMode === mode.id} onClick={() => setValues(current => ({ ...current, teachingMode: mode.id }))}
          className={`h-11 rounded-lg border text-sm transition ${values.teachingMode === mode.id ? 'border-primary bg-primary text-white' : 'border-neutral-300 bg-white text-neutral-700 hover:bg-neutral-50'}`}>{mode.name}</button>)}</div>
        {errors.teachingMode && <p className="mt-1.5 text-xs text-red-600">{errors.teachingMode}</p>}
      </div>
      {!online && <div>
        <p className="mb-2 block text-sm font-medium">Teaching areas</p>
        <p className="mb-3 text-xs text-neutral-500">Select the areas where you can teach in person.</p>
        {locations.isPending ? <p role="status" className="text-sm text-stone-500">Loading areas…</p>
          : locations.isError ? <div role="alert" className="text-sm text-red-600">{getTutorProfileErrorMessage(locations.error)} <ProfileButton onClick={() => locations.refetch()}>Try again</ProfileButton></div>
            : <div className="flex flex-wrap gap-2">{options.map(area => <Chip key={area.id} value={area.id} selected={values.areas.includes(area.id)} onClick={() => toggleArea(area.id)}>{area.name}</Chip>)}</div>}
      </div>}
    </fieldset>
    {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
    <div className="flex flex-wrap gap-2 border-t border-stone-200 pt-4">
      <ProfileButton type="submit" variant="solid" disabled={busy}>{busy ? 'Saving…' : tutor ? 'Save teaching information' : 'Create tutor profile'}</ProfileButton>
      {onClose && <ProfileButton disabled={busy} onClick={onClose}>Cancel</ProfileButton>}
    </div>
  </form>
}
