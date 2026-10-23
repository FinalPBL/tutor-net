import { useState } from 'react'
import { useFormSubmission, toggleSelection } from '@/shared/model'
import { ONLINE_MODE, OPTIONAL_FIELDS } from '@/features/tutor-profile-setup/model/constants.js'
import { validateTutorProfile } from '@/features/tutor-profile-setup/model/validation.js'

export function useTutorProfileForm(onSuccess) {
  const [headline, setHeadline] = useState('')
  const [subjects, setSubjects] = useState([])
  const [grades, setGrades] = useState([])
  const toggleSubject = id => setSubjects(current => toggleSelection(current, id))
  const toggleGrade = id => setGrades(current => toggleSelection(current, id))
  const [bio, setBio] = useState('')
  const [photo, setPhoto] = useState(null)
  const [teachingMode, setTeachingMode] = useState(ONLINE_MODE)
  const [experienceYears, setExperienceYears] = useState('')
  const [teachingAreas, setTeachingAreas] = useState([])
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
  const submission = useFormSubmission({ values: { headline, subjects, grades, photo, bio, teachingMode, experienceYears, teachingAreas }, validate: validateTutorProfile, optionalFields: OPTIONAL_FIELDS, onSuccess })
  return { headline, setHeadline, subjects, toggleSubject, grades, toggleGrade, bio, setBio, photo, setPhoto, teachingMode, changeTeachingMode, experienceYears, setExperienceYears, teachingAreas, toggleArea, ...submission }
}
