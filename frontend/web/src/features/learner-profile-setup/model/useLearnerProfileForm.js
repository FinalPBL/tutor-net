import { useEffect, useMemo, useState } from 'react'
import { useFormSubmission } from '@/shared/model'
import { GRADES } from '@/shared/constants'
import { OPTIONAL_FIELDS } from '@/features/learner-profile-setup/model/constants.js'
import { getLearnerFieldErrors, validateLearnerProfile } from '@/features/learner-profile-setup/model/validation.js'

const GRADE_IDS = GRADES.map(grade => grade.id)

// `locationIds` (when loaded) restricts the location to the Backend's list.
export function useLearnerProfileForm(onSuccess, initialValues = {}, onValuesChange, { locationIds } = {}) {
  const [grade, setGrade] = useState(initialValues.grade ?? '')
  const [location, setLocation] = useState(initialValues.location ?? '')
  const [photo, setPhoto] = useState(null)
  const [attempted, setAttempted] = useState(false)
  const values = useMemo(() => ({ grade, location, photo }), [grade, location, photo])
  useEffect(() => { onValuesChange?.(values) }, [values, onValuesChange])
  const options = { gradeIds: GRADE_IDS, locationIds }
  const submission = useFormSubmission({ values, validate: current => validateLearnerProfile(current, options), optionalFields: OPTIONAL_FIELDS, onSuccess })
  // Inline errors appear after the first attempt and then follow the input.
  const fieldErrors = attempted ? getLearnerFieldErrors(values, options) : {}
  return {
    grade, setGrade, location, setLocation, photo, setPhoto, fieldErrors, ...submission,
    handleSubmit: event => { setAttempted(true); submission.handleSubmit(event) },
    handleSkip: () => { setAttempted(true); submission.handleSkip() },
  }
}
