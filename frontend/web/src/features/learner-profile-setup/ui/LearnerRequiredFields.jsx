import { MultiSelectField, SelectField } from '@/shared/ui'
import { GRADES, SUBJECTS, UNSUPPORTED_HINT } from '@/features/learner-profile-setup/model/constants'

// Location options come from the Profile Service (GET /api/v1/locations).
export function LearnerRequiredFields({ model, locations = {}, errors = {} }) {
  const placeholder = locations.pending ? 'Loading locations…' : locations.error ? 'Locations unavailable' : 'Select area'
  return <>
    <div id="profile-details" className="mb-6 grid gap-4 md:grid-cols-2">
      <SelectField id="grade" required label="Current grade or level" value={model.grade} onChange={event => model.setGrade(event.target.value)} placeholder="Select grade" options={GRADES} error={errors.grade} />
      <SelectField id="location" label="Location (optional)" value={model.location} onChange={event => model.setLocation(event.target.value)} placeholder={placeholder} options={locations.options ?? []} disabled={locations.pending} error={errors.location} />
    </div>
    {locations.error && <p role="alert" className="-mt-4 mb-6 text-xs text-red-600">{locations.error}</p>}
    <MultiSelectField id="learner-subjects" label="Subjects you're interested in" options={SUBJECTS} values={[]} onToggle={() => {}} disabled hint={UNSUPPORTED_HINT} />
  </>
}
