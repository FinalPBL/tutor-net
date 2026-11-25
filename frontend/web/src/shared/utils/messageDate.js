const timeZone = 'Asia/Ho_Chi_Minh'
const dateKey = value => new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(value))
export const formatMessageTime = value => new Date(value).toLocaleTimeString('en-GB', { timeZone, hour: '2-digit', minute: '2-digit' })
export const formatMessageDate = value => new Date(value).toLocaleDateString('en-GB', { timeZone, day: 'numeric', month: 'short', year: 'numeric' })
export function formatConversationDate(value, now = new Date()) {
  const key = dateKey(value)
  // Compare calendar days in Vietnam, independent of the browser's timezone.
  const calendarDay = input => {
    const parts = new Intl.DateTimeFormat('en-GB', { timeZone, year: 'numeric', month: 'numeric', day: 'numeric' }).formatToParts(new Date(input))
    const part = type => Number(parts.find(item => item.type === type).value)
    return Date.UTC(part('year'), part('month') - 1, part('day'))
  }
  const days = Math.round((calendarDay(now) - calendarDay(value)) / 86400000)
  if (key === dateKey(now)) return formatMessageTime(value)
  if (days === 1) return 'Yesterday'
  if (days > 1 && days < 7) return new Date(value).toLocaleDateString('en-GB', { timeZone, weekday: 'short' })
  return formatMessageDate(value)
}
