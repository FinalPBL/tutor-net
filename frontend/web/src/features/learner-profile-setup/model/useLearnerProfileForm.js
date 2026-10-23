import { useState } from 'react'
import { useFormSubmission, toggleSelection } from '@/shared/model'
import { OPTIONAL_FIELDS } from '@/features/learner-profile-setup/model/constants.js'
import { validateLearnerProfile } from '@/features/learner-profile-setup/model/validation.js'

export function useLearnerProfileForm(onSuccess) {
  const [grade, setGrade] = useState('')
  const [location, setLocation] = useState('')
  const [subjects, setSubjects] = useState([])
  const [learningGoal, setLearningGoal] = useState('')
  const [photo, setPhoto] = useState(null)
  function toggleSubject(subject) {
    setSubjects(current => toggleSelection(current, subject))
  }
  const submission = useFormSubmission({ values: { grade, location, interestedSubjects: subjects, learningGoal, photo }, validate: validateLearnerProfile, optionalFields: OPTIONAL_FIELDS, onSuccess })
  return { grade, setGrade, location, setLocation, subjects, toggleSubject, learningGoal, setLearningGoal, photo, setPhoto, ...submission }
}
