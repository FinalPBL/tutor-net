const THOUSAND = 1000
const ONE = 1
const numberFormatter = new Intl.NumberFormat('en-US', { maximumFractionDigits: 3 })
const DAY_LABELS = Object.freeze({
  MONDAY: 'Mon', TUESDAY: 'Tue', WEDNESDAY: 'Wed', THURSDAY: 'Thu',
  FRIDAY: 'Fri', SATURDAY: 'Sat', SUNDAY: 'Sun',
})

export function formatPriceRange({ min, max, currency, unit }, { compact = true } = {}) {
  const formatAmount = value => compact && Math.abs(value) >= THOUSAND
    ? numberFormatter.format(value / THOUSAND) + 'k'
    : numberFormatter.format(value)
  const currencySymbol = new Intl.NumberFormat('en-US', {
    style: 'currency', currency, currencyDisplay: 'narrowSymbol',
  }).formatToParts(0).find(part => part.type === 'currency').value
  const amount = formatAmount(min) + (min === max ? '' : '–' + formatAmount(max))
  return `${amount} ${currencySymbol} / ${unit}`
}

export const formatRate = formatPriceRange

export function formatPreferredTimes(times) {
  const groups = new Map()
  for (const { dayOfWeek, startTime, endTime } of times) {
    const range = `${startTime}–${endTime}`
    if (!groups.has(range)) groups.set(range, new Set())
    groups.get(range).add(DAY_LABELS[dayOfWeek])
  }
  return Array.from(groups, ([range, days]) => `${[...days].join(', ')} · ${range}`).join('; ')
}

// FIX-25: hours shown to the quarter hour ("1.5 h", "4.5 h", "2 h").
export const formatHours = minutes => `${Number((minutes / 60).toFixed(2))} h`

// Weekly totals from stored schedule windows: "3 sessions · 4.5 h per week".
export function scheduleSummary(windows) {
  const list = windows ?? []
  if (!list.length) return null
  const minutesOf = time => { const [hours, minutes] = String(time ?? '').split(':').map(Number); return hours * 60 + minutes }
  const total = list.reduce((sum, window) => sum + Math.max(0, minutesOf(window.endTime) - minutesOf(window.startTime) || 0), 0)
  return `${list.length} ${list.length === 1 ? 'session' : 'sessions'} · ${formatHours(total)} per week`
}

export function pluralize(count, singular, plural = singular + 's', zero = `${count} ${plural}`) {
  return count === 0 ? zero : `${count} ${count === ONE ? singular : plural}`
}

export function formatTeachingMode(mode) {
  return mode ? mode.charAt(0) + mode.slice(1).toLowerCase() : ''
}

export function formatRelativeTime(value) {
  return value ?? ''
}
