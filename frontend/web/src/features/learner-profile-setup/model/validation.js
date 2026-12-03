// Grade is required: it is one of the two details the Backend needs for a complete learner
// profile (learner.missingFields). Location is optional, as in the contract (not a completion
// field). Values come from fixed options (grades) or GET /locations.
export function getLearnerFieldErrors({ grade, location }, { gradeIds, locationIds } = {}) {
  const errors = {}
  if (!grade) errors.grade = 'Please select your current grade or level.'
  else if (gradeIds && !gradeIds.includes(grade)) errors.grade = 'Choose a grade from the list.'
  if (location && locationIds && !locationIds.includes(location)) errors.location = 'Choose a location from the list.'
  return errors
}

export function validateLearnerProfile(values, options) {
  return Object.values(getLearnerFieldErrors(values, options))[0] ?? ''
}
