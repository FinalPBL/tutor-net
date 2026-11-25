import { Chip, TextField, MultiSelectField } from '@/shared/ui'
import { LOCATIONS, TEACHING_MODE_OPTIONS, ONLINE_MODE, MIN_EXPERIENCE, MAX_EXPERIENCE } from '@/features/tutor-profile-setup/model/constants.js'

import { SUBJECTS, GRADES } from '@/shared/constants'

export function TutorRequiredFields({ model }) {
  return <>
      <TextField id="headline" label="Headline" placeholder="e.g. Math tutor for grades 6–9 · Patient, practical lessons" required className="mb-5" value={model.headline} onChange={event => model.setHeadline(event.target.value)} />
      <MultiSelectField id="tutor-subjects" label="Subjects you teach" required options={SUBJECTS} values={model.subjects} onToggle={model.toggleSubject} />
      <MultiSelectField id="tutor-grades" label="Grades" required options={GRADES} values={model.grades} onToggle={model.toggleGrade} />
      <div id="profile-details" className="mb-5">
        <label className="mb-2 block text-sm font-medium">
          Teaching mode <span className="text-red-600">*</span>
        </label>

        <div className="grid grid-cols-3 gap-2">
          {TEACHING_MODE_OPTIONS.map((mode) => (
            <button
              key={mode.id}
              type="button"
              aria-pressed={model.teachingMode === mode.id}
              onClick={() => model.changeTeachingMode(mode.id)}
              className={`h-11 rounded-lg border text-sm transition ${
                model.teachingMode === mode.id
                  ? 'border-primary bg-primary text-white'
                  : 'border-neutral-300 bg-white text-neutral-700 hover:bg-neutral-50'
              }`}
            >
              {mode.name}
            </button>
          ))}
        </div>
      </div>

      <div className="mb-5">
        <TextField id="experienceYears" label="Years of experience" type="number" min={MIN_EXPERIENCE} max={MAX_EXPERIENCE} required value={model.experienceYears} onChange={(event) => model.setExperienceYears(event.target.value)} placeholder="e.g. 2" />
      </div>

      {model.teachingMode !== ONLINE_MODE && (
      <div className="mb-6">
        <label className="mb-2 block text-sm font-medium">
          Teaching areas
        </label>

        <p className="mb-3 text-xs text-neutral-500">
          Select the areas where you can teach in person.
        </p>

        <div className="flex flex-wrap gap-2">
          {LOCATIONS.map((area) => {
            const selected = model.teachingAreas.includes(area.id)

            return (
              <Chip value={area.id} key={area.id} selected={selected} onClick={() => model.toggleArea(area.id)}>{area.name}</Chip>
            )
          })}
        </div>
      </div>

      )}
  </>
}
