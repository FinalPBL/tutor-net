import { MultiSelectField, SelectField } from '@/shared/ui'
import { GRADES, LOCATIONS, SUBJECTS } from '@/features/learner-profile-setup/model/constants'

export function LearnerRequiredFields({ model }) {
  return <>
    <div id="profile-details" className="mb-6 grid gap-4 md:grid-cols-2">
      <SelectField id="grade" required label="Current grade or level" value={model.grade} onChange={event => model.setGrade(event.target.value)} placeholder="Select grade" options={GRADES} />
      <SelectField id="location" required label="Location" value={model.location} onChange={event => model.setLocation(event.target.value)} placeholder="Select area" options={LOCATIONS} />
    </div>
    <MultiSelectField id="learner-subjects" label="Subjects you're interested in" required options={SUBJECTS} values={model.subjects} onToggle={model.toggleSubject} />
  </>
}
