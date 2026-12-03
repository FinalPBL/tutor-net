import { DAY_OPTIONS } from '@/features/opportunity-filter'
export { formatHours } from '@/shared/utils'

// FIX-25 Weekly Schedule. Stored as Marketplace TimePreference windows (one per chosen day:
// dayOfWeek, startTime, endTime = start + session duration; BE: start < end, same day, unique).
export const SESSION_DURATIONS = Object.freeze([60, 90, 120])
export const DEFAULT_SESSION_DURATION = 90
export const DEFAULT_START_TIME = '18:00'
export const SCHEDULE_STEP_MINUTES = 15
const DAY_END = 24 * 60

const toMinutes = time => {
  const match = /^(\d{2}):(\d{2})/.exec(time ?? '')
  return match ? Number(match[1]) * 60 + Number(match[2]) : NaN
}
const toTime = minutes => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`

// Start times on the 15-minute grid whose session still ends the same day (the BE rejects end ≤ start).
export function startTimeOptions(duration) {
  const options = []
  for (let minutes = 0; minutes + duration < DAY_END; minutes += SCHEDULE_STEP_MINUTES) options.push(toTime(minutes))
  return options
}

export function sessionEnd(start, duration) {
  const minutes = toMinutes(start) + duration
  return Number.isFinite(minutes) && minutes < DAY_END ? toTime(minutes) : null
}

// Chosen days in week order: [{ day, start, end }].
export function scheduleSessions(schedule, duration) {
  return DAY_OPTIONS.filter(option => schedule?.[option.id] !== undefined)
    .map(option => ({ day: option.id, start: schedule[option.id], end: sessionEnd(schedule[option.id], duration) }))
}

export function weeklyTotals(sessions, duration) {
  return { sessions: sessions.length, minutes: sessions.length * duration }
}

export function validateSchedule(schedule, duration) {
  if (!SESSION_DURATIONS.includes(duration)) return 'Choose a session length of 60, 90 or 120 minutes.'
  const sessions = scheduleSessions(schedule, duration)
  if (!sessions.length) return 'Choose at least one day.'
  const allowed = new Set(startTimeOptions(duration))
  const late = sessions.find(session => !allowed.has(session.start))
  if (late) return `${DAY_OPTIONS.find(option => option.id === late.day).name}: choose a start time on the quarter hour that ends by 23:45.`
  return null
}

// Contract windows for the request body.
export const scheduleToWindows = (schedule, duration) => scheduleSessions(schedule, duration)
  .map(session => ({ dayOfWeek: session.day, startTime: `${session.start}:00`, endTime: `${session.end}:00` }))

// Stored windows → editor values. They fit when there is one window per day, all of one supported
// length, starting on the quarter hour; otherwise the editor keeps them unchanged (old schedules).
export function windowsToSchedule(windows) {
  const list = windows ?? []
  const lengths = new Set(list.map(window => toMinutes(window.endTime) - toMinutes(window.startTime)))
  const duration = lengths.size === 1 ? [...lengths][0] : NaN
  const days = new Set(list.map(window => window.dayOfWeek))
  const fits = list.length > 0 && days.size === list.length && SESSION_DURATIONS.includes(duration)
    && list.every(window => toMinutes(window.startTime) % SCHEDULE_STEP_MINUTES === 0 && DAY_OPTIONS.some(option => option.id === window.dayOfWeek))
  if (!fits) return { schedule: {}, duration: DEFAULT_SESSION_DURATION, fits: false }
  return { schedule: Object.fromEntries(list.map(window => [window.dayOfWeek, window.startTime.slice(0, 5)])), duration, fits: true }
}
