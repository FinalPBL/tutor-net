// eslint-disable-next-line no-unused-vars
import React from 'react'
import { DAY_OPTIONS } from '@/features/opportunity-filter'
import { ChipGroup } from '@/features/opportunity-filter/ui/ChipGroup'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { SelectField } from '@/shared/ui'
import { DEFAULT_START_TIME, formatHours, scheduleSessions, SESSION_DURATIONS, startTimeOptions, weeklyTotals } from '../model/weeklySchedule'

const DURATION_OPTIONS = SESSION_DURATIONS.map(minutes => ({ id: String(minutes), name: `${minutes} minutes` }))

// FIX-25 Weekly Schedule: days of the week, a start time per day (15-minute steps) and one session
// length; the end time and the weekly totals are worked out from them.
export function WeeklyScheduleField({ id, schedule, duration, onChange, error }) {
  const sessions = scheduleSessions(schedule, duration)
  const totals = weeklyTotals(sessions, duration)
  const starts = startTimeOptions(duration)
  const lastStart = starts.at(-1)
  const set = (nextSchedule, nextDuration = duration) => onChange({ schedule: nextSchedule, sessionDuration: nextDuration })
  const toggleDay = day => {
    const next = { ...schedule }
    if (day in next) delete next[day]
    else next[day] = sessions.at(-1)?.start ?? DEFAULT_START_TIME
    set(next)
  }
  // A longer session can push a late start past midnight: such starts move to the latest allowed.
  const changeDuration = minutes => set(Object.fromEntries(Object.entries(schedule).map(([day, start]) => [day, startTimeOptions(minutes).includes(start) ? start : startTimeOptions(minutes).at(-1)])), minutes)

  return (
    <div className="grid gap-3">
      <div>
        <p className={`mb-2 ${FILTER_CONTROL_TOKENS.subLabel}`}>Days *</p>
        <ChipGroup label="Days" options={DAY_OPTIONS} values={sessions.map(session => session.day)} onToggle={toggleDay} />
      </div>
      <div className="max-w-xs"><SelectField id={`${id}-duration`} label="Session length" options={DURATION_OPTIONS} value={String(duration)} onChange={event => changeDuration(Number(event.target.value))} /></div>
      {sessions.length > 0 && <ul aria-label="Start time for each day" className="grid gap-2">
        {sessions.map(session => {
          const name = DAY_OPTIONS.find(option => option.id === session.day).name
          return <li key={session.day} data-schedule-day={session.day} className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
            <label htmlFor={`${id}-${session.day}`} className="w-10 font-semibold text-stone-800">{name}</label>
            <select id={`${id}-${session.day}`} value={session.start} onChange={event => set({ ...schedule, [session.day]: event.target.value })}
              className="min-h-10 rounded-lg border border-stone-300 bg-white px-3 text-sm focus-visible:outline-2 focus-visible:outline-primary">
              {!starts.includes(session.start) && <option value={session.start}>{session.start}</option>}
              {starts.map(time => <option key={time} value={time}>{time}</option>)}
            </select>
            <span className="text-stone-600">to <span data-schedule-end>{session.end ?? '—'}</span></span>
          </li>
        })}
      </ul>}
      {sessions.length > 0 && <p data-schedule-summary className="text-sm font-medium text-stone-700">{totals.sessions} {totals.sessions === 1 ? 'session' : 'sessions'} · {formatHours(totals.minutes)} per week</p>}
      <p className="text-xs text-stone-500">Start times every 15 minutes, up to {lastStart}; each session ends the same day.</p>
      {error && <p className="text-xs text-red-600">{error}</p>}
    </div>
  )
}
