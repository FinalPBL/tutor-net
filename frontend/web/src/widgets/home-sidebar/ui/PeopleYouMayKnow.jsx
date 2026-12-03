import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Card, HOME_STYLES } from '@/shared/ui'
import { SuggestedPeople } from '@/widgets/home-sidebar/ui/SuggestedPeople'

// Home sidebar: People you may know from the Social Graph (real suggestions only). When the
// Social Graph cannot be reached the card says so; no sample people are suggested.
export function PeopleYouMayKnow({ title = 'People you may know' }) {
  return (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
      <h2 className={`${HOME_STYLES.cardTitle} break-words`} title={title}>{title}</h2>
      <SuggestedPeople limit={3} unavailable={<p className="mt-2 text-sm leading-relaxed text-stone-600">Suggestions are not available right now.</p>} />
      <Link to={ROUTES.network} className={HOME_STYLES.footerAction}>
        Go to My Network →
      </Link>
    </Card></div>
  )
}
