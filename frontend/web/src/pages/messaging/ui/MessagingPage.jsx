import { Link } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { FeatureUnavailable, MessageIcon, SearchIcon } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import logoSrc from '@/shared/assets/logo.png'
import './messaging.css'

// Messaging on `dev` rejects Identity access tokens (BE-027; fixed on the Messaging feature branch,
// which also needs Firebase, not merged or configured). The two-pane layout stays — conversation
// list and conversation — without sample conversations; chat with matched tutors and learners
// arrives with the real service.
export function MessagingPage() {
  const user = getCurrentUser()
  const tutor = useAccountMode().mode === 'tutor'
  const matches = tutor ? ROUTES.myTeaching : ROUTES.myLearning
  return <div className="messaging-shell">
    <AppHeader logoSrc={logoSrc} userInitials={user.initials} />
    <main className="messaging-workspace">
      <section className="messaging-list" aria-label="Conversations">
        <div className="messaging-list-heading"><h1 className="text-xl font-semibold">Messaging</h1></div>
        <div className="messaging-search"><label className="sr-only" htmlFor="conversation-search">Search conversations</label><SearchIcon className="h-4 w-4" /><input id="conversation-search" type="search" disabled placeholder="Search conversations" /></div>
        <div className="messaging-list-scroll">
          <div className="messaging-empty"><span aria-hidden="true" className="messaging-empty-icon"><MessageIcon className="h-7 w-7" /></span><h2 className="text-lg font-semibold">No conversations</h2><p className="mt-2 text-sm text-stone-600">Conversations appear here once messaging is available.</p></div>
        </div>
      </section>
      <section className="messaging-idle" aria-label="Conversation">
        <FeatureUnavailable title="Messaging is not available yet" icon={<MessageIcon />}
          action={<Link to={matches} className={getPillButtonClassName({ variant: 'solid' })}>{tutor ? 'Go to My Teaching' : 'Go to My Learning'}</Link>}>
          You will be able to chat with the {tutor ? 'learners' : 'tutors'} you are matched with once TutorNET’s messaging service is connected. Nothing is sent from this page today.
        </FeatureUnavailable>
      </section>
    </main>
  </div>
}
