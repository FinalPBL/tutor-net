import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Card, HOME_STYLES } from '@/shared/ui'

// Suggestions and following come from the Social Graph service, which is not available yet. The
// card keeps its place on Home and says so; no sample people are suggested.
export function PeopleYouMayKnow({ title = 'People you may know' }) {
  return (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
      <h2 className={`${HOME_STYLES.cardTitle} truncate`} title={title}>{title}</h2>
      <p className="mt-2 text-sm leading-relaxed text-stone-600">Suggestions are not available yet. They will appear here once connections are available.</p>
      <Link to={ROUTES.network} className={HOME_STYLES.footerAction}>
        Go to My Network →
      </Link>
    </Card></div>
  )
}
