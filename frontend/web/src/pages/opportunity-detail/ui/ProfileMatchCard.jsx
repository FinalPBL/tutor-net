import { getProfileMatch } from '@/entities/opportunity'
import { Card, CheckIcon } from '@/shared/ui'

const MATCH_TONES = Object.freeze({ match: 'text-green-700', mismatch: 'text-amber-700' })

export function ProfileMatchCard({ opportunity, tutorProfile, compact = false }) {
  const match = getProfileMatch(opportunity, tutorProfile)
  return (
    <Card padding="compact">
      <h2 className={`${compact ? 'text-base' : 'text-lg'} font-semibold text-stone-900`}>Match with your profile</h2>
      <p className={`${compact ? 'mt-1 text-xs' : 'mt-2 text-sm'} font-medium text-primary`}>{match.summary}</p>
      <ul className={compact ? 'mt-3 space-y-2' : 'mt-4 space-y-4'}>
        {match.rows.map(row => (
          <li key={row.key} className="flex items-start gap-2">
            <span className={MATCH_TONES[row.matches ? 'match' : 'mismatch']} aria-label={row.matches ? 'Match' : 'Mismatch'}>
              {row.matches ? <CheckIcon className="h-4 w-4" /> : <span className="inline-flex h-4 w-4 items-center justify-center font-semibold" aria-hidden="true">!</span>}
            </span>
            <div className="min-w-0 text-xs leading-relaxed">
              <p className="font-semibold text-stone-800">{row.label}</p>
              <p className="text-stone-500">{row.note}</p>
            </div>
          </li>
        ))}
      </ul>
    </Card>
  )
}
