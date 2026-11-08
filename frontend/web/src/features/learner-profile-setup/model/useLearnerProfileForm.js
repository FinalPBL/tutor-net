import { useEffect, useMemo, useState } from 'react'
import { useFormSubmission, toggleSelection } from '@/shared/model'
import { OPTIONAL_FIELDS } from '@/features/learner-profile-setup/model/constants.js'
import { validateLearnerProfile } from '@/features/learner-profile-setup/model/validation.js'

export function useLearnerProfileForm(onSuccess, initialValues = {}, onValuesChange) {
  const [grade, setGrade] = useState(initialValues.grade ?? '')
  const [location, setLocation] = useState(initialValues.location ?? '')
  const [subjects, setSubjects] = useState(initialValues.interestedSubjects ?? [])
  const [learningGoal, setLearningGoal] = useState(initialValues.learningGoal ?? '')
  const [photo, setPhoto] = useState(null)
  function toggleSubject(subject) {
    setSubjects(current => toggleSelection(current, subject))
  }
  const values = useMemo(() => ({ grade, location, interestedSubjects: subjects, learningGoal, photo }), [grade, location, subjects, learningGoal, photo])
  useEffect(() => { onValuesChange?.(values) }, [values, onValuesChange])
  const submission = useFormSubmission({ values, validate: validateLearnerProfile, optionalFields: OPTIONAL_FIELDS, onSuccess })
  return { grade, setGrade, location, setLocation, subjects, toggleSubject, learningGoal, setLearningGoal, photo, setPhoto, ...submission }
}
