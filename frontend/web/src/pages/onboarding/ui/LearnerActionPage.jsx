import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ProfileStatus, getLearnerCompletion, useMyProfile } from '@/entities/profile'
import { NETWORK_PEOPLE } from '@/entities/user'
import { CreateTutorRequestModal } from '@/features/create-tutor-request'
import { Card, TextField, Avatar } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

export function LearnerActionPage({ action }) {
  const query = useMyProfile()
  const completion = getLearnerCompletion(query.profile)
  const account = useAccountMode()
  const navigate = useNavigate()
  const [search, setSearch] = useState('')
  const [created, setCreated] = useState(false)
  const succeeded = useRef(false)
  const find = action === 'find-tutors'
  const tutors = NETWORK_PEOPLE.filter(person => person.role === 'Tutor' && `${person.name} ${person.subject ?? ''}`.toLowerCase().includes(search.toLowerCase()))
  return (
    <main className="mx-auto min-h-screen max-w-3xl px-5 py-10">
      <Link to={ROUTES.home} className="mb-6 inline-block text-sm text-primary underline">Back to Dashboard</Link>
      {!query.profile ? <Card><ProfileStatus query={query} /></Card> : !completion.complete ? <Card>
        <h1 className="text-2xl font-semibold">Complete your learner profile</h1>
        <p className="my-5 text-sm leading-relaxed text-neutral-600">{completion.status} ({completion.summary}). Complete it before {find ? 'finding a tutor' : 'posting a learning request'}. You can keep browsing the Dashboard without completing this step.</p>
        {/* Full name is edited in My Profile; the learner form covers the grade. */}
        <Link to={completion.missing.length && completion.missing.every(field => field === 'fullName') ? ROUTES.me : `${ROUTES.learnerCompletion}?next=${action}`} className={getPillButtonClassName({ variant: 'solid', className: 'inline-block' })}>{completion.missing.length && completion.missing.every(field => field === 'fullName') ? 'Add your full name' : 'Complete Learner Profile'}</Link>
      </Card> : find ? <>
        <h1 className="mb-4 text-3xl font-medium">Find Tutors</h1>
        <p className="mb-5 text-sm text-neutral-600">Tutor search is unavailable until the real Skill/Marketplace search contract is integrated.</p>
        <TextField label="Search tutors" value={search} onChange={event => setSearch(event.target.value)} placeholder="Name or subject" className="mb-5" />
        <div className="grid gap-4 sm:grid-cols-2">{tutors.map(tutor => <Card key={tutor.id}>
          <Avatar initials={tutor.initials} />
          <h2 className="mt-3 font-semibold">{tutor.name}</h2>
          <p className="text-sm text-neutral-600">{tutor.subtitle}</p>
          {tutor.subject && <p className="mt-2 text-sm text-primary">{tutor.subject}</p>}
        </Card>)}</div>
        {!tutors.length && <p role="status" className="mt-5 text-sm text-neutral-600">No tutor results are available.</p>}
      </> : <>
        <h1 className="text-3xl font-medium">Post Learning Request</h1>
        <p className="mt-3 text-sm text-neutral-600">Request creation is unavailable until the published Marketplace contract is mapped.</p>
        {created ? <p role="status" className="mt-5 text-primary">Learning request created.</p>
          : <CreateTutorRequestModal user={account.user} onSuccess={() => { succeeded.current = true; setCreated(true) }} onClose={() => { if (!succeeded.current) navigate(ROUTES.home) }} />}
      </>}
    </main>
  )
}
