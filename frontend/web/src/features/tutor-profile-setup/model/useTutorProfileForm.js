import { useEffect, useMemo, useState } from 'react'
import { useFormSubmission, toggleSelection } from '@/shared/model'
import { ONLINE_MODE, OPTIONAL_FIELDS } from '@/features/tutor-profile-setup/model/constants.js'
import { validateTutorProfile } from '@/features/tutor-profile-setup/model/validation.js'

export function useTutorProfileForm(onSuccess, initialValues = {}, onValuesChange) {
  const [headline, setHeadline] = useState(initialValues.headline ?? '')
  const [subjects, setSubjects] = useState(initialValues.subjects ?? [])
  const [grades, setGrades] = useState(initialValues.grades ?? [])
  const toggleSubject = id => setSubjects(current => toggleSelection(current, id))
  const toggleGrade = id => setGrades(current => toggleSelection(current, id))
  const [bio, setBio] = useState(initialValues.bio ?? '')
  const [photo, setPhoto] = useState(null)
  const [teachingMode, setTeachingMode] = useState(initialValues.teachingMode ?? ONLINE_MODE)
  const [experienceYears, setExperienceYears] = useState(initialValues.experienceYears ?? '')
  const [teachingAreas, setTeachingAreas] = useState(initialValues.teachingAreas ?? [])
  function toggleArea(area) {
    setTeachingAreas(current => {
      if (current.includes(area)) return current.filter(item => item !== area)
      return [...current, area]
    })
  }
  function changeTeachingMode(mode) {
    setTeachingMode(mode)
    if (mode === ONLINE_MODE) setTeachingAreas([])
  }
  const [extra, setExtra] = useState(() => Object.fromEntries(['fullName', 'location', 'education', 'certifications', 'achievements', 'availability', 'hourlyRate'].map(key => [key, initialValues[key] ?? ''])))
  const values = useMemo(() => ({ headline, subjects, grades, photo, bio, teachingMode, experienceYears, teachingAreas, ...extra }), [headline, subjects, grades, photo, bio, teachingMode, experienceYears, teachingAreas, extra])
  useEffect(() => { onValuesChange?.(values) }, [values, onValuesChange])
  const submission = useFormSubmission({ values, validate: validateTutorProfile, optionalFields: OPTIONAL_FIELDS, onSuccess })
  return { headline, setHeadline, subjects, toggleSubject, grades, toggleGrade, bio, setBio, photo, setPhoto, teachingMode, changeTeachingMode, experienceYears, setExperienceYears, teachingAreas, toggleArea, values, extra, setExtra, ...submission }
}
