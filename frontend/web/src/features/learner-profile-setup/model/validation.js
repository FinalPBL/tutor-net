export function validateLearnerProfile({ grade, location, interestedSubjects }) {
  if (!grade) return 'Please select your current grade or level'
  if (!location) return 'Please select your location'
  if (!interestedSubjects.length) return 'Please select at least one subject'
  return ''
}
