import { GRADES, SUBJECTS, TEACHING_MODES } from '@/shared/constants'
import { formatPriceRange, formatPreferredTimes, formatTeachingMode } from '@/shared/utils'

const labelFor = (items, id) => items.find(item => item.id === id)?.name ?? id ?? 'Not specified'
const matchesRange = (required, available) => required.dayOfWeek === available.dayOfWeek
  && available.startTime <= required.startTime && available.endTime >= required.endTime

export function getProfileMatch(opportunity, tutorProfile = {}) {
  const request = opportunity?.request ?? opportunity ?? {}
  const { subjects = [], grades = [], teachingAreas = [], teachingModes = [], preferredTimes = [], listedRate } = tutorProfile
  const requestedTimes = request.preferredTimes ?? []
  const online = request.teachingMode === TEACHING_MODES.ONLINE
  const requiredModes = request.teachingMode === TEACHING_MODES.HYBRID
    ? [TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE] : [request.teachingMode]
  const modeMatches = Boolean(request.teachingMode) && requiredModes.every(mode =>
    teachingModes.includes(mode) || teachingModes.includes(TEACHING_MODES.HYBRID))
  const rateComparable = listedRate && request.rate
    && listedRate.currency === request.rate.currency && listedRate.unit === request.rate.unit
  const rateMatches = Boolean(rateComparable && listedRate.min <= request.rate.max && listedRate.max >= request.rate.min)
  const unmatchedSlots = requestedTimes.filter(slot => !preferredTimes.some(available => matchesRange(slot, available)))
  const scheduleNote = !preferredTimes.length
    ? 'Add your availability to compare'
    : !requestedTimes.length
      ? 'Request has no preferred times'
      : unmatchedSlots.length
        ? `No availability overlap for ${formatPreferredTimes(unmatchedSlots)}`
        : 'All requested times fit your availability'
  const rows = [
    { key: 'subject', label: 'Subject', matches: subjects.includes(request.subjectId), note: labelFor(SUBJECTS, request.subjectId) },
    { key: 'grade', label: 'Grade', matches: grades.includes(request.gradeId), note: labelFor(GRADES, request.gradeId) },
    { key: 'area', label: 'Area', matches: online || teachingAreas.includes(request.location), note: online ? 'Online: no travel needed' : request.location ?? 'Area not specified' },
    { key: 'mode', label: 'Teaching mode', matches: modeMatches, note: formatTeachingMode(request.teachingMode) || 'Mode not specified' },
    { key: 'schedule', label: 'Schedule', matches: requestedTimes.length > 0 && unmatchedSlots.length === 0, note: scheduleNote },
    { key: 'rate', label: 'Rate vs. budget', matches: rateMatches, note: !listedRate ? 'Add your listed rate to compare' : !rateComparable ? 'Currency or session unit differs, or budget is missing' : `Your rate: ${formatPriceRange(listedRate)}; budget: ${formatPriceRange(request.rate)}` },
  ].map(row => ({ ...row, matches: Boolean(row.matches), note: row.matches ? row.note : row.key === 'subject' || row.key === 'grade' || row.key === 'area' || row.key === 'mode' ? row.note + ' is not in your profile' : row.note }))
  const matchedCount = rows.filter(row => row.matches).length
  return { rows, matchedCount, totalCount: rows.length, summary: `${matchedCount}/${rows.length} criteria matched` }
}
