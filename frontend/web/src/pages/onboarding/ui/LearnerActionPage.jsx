import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ProfileStatus, getLearnerCompletion, useMyProfile } from '@/entities/profile'
import { useRemoteTutorSearch } from '@/features/opportunity-search/model/useRemoteTutorSearch'
import { CreateTutorRequestModal } from '@/features/create-tutor-request'
import { Card, SelectField } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

export function LearnerActionPage({ action }) {
  const query = useMyProfile()
  const completion = getLearnerCompletion(query.profile)
  const account = useAccountMode()
  const navigate = useNavigate()
  const [subjectId, setSubjectId] = useState('')
  const [gradeId, setGradeId] = useState('')
  const [page, setPage] = useState(0)
  const [created, setCreated] = useState(false)
  const succeeded = useRef(false)
  const find = action === 'find-tutors'
  const eligibleToSearch = find && Boolean(query.profile) && completion.complete
  const { catalog, tutorSearch } = useRemoteTutorSearch({ actorId: account.user.id, subjectId, gradeId, page, enabled: eligibleToSearch })
  const tutors = Array.isArray(tutorSearch.data?.items) ? tutorSearch.data.items : []
  const [subjects, grades] = catalog.data ?? [[], []]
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
        <p className="mb-5 text-sm text-neutral-600">Browse visible tutor profiles and filter by subject or grade.</p>
        <div className="mb-5 grid gap-4 sm:grid-cols-2">
          <SelectField id="tutor-search-subject" label="Subject" placeholder={catalog.isError ? 'Subjects unavailable' : 'All subjects'} options={subjects} value={subjectId} disabled={!catalog.data || catalog.isError} onChange={event => { setSubjectId(event.target.value); setPage(0) }} />
          <SelectField id="tutor-search-grade" label="Grade" placeholder={catalog.isError ? 'Grades unavailable' : 'All grades'} options={grades} value={gradeId} disabled={!catalog.data || catalog.isError} onChange={event => { setGradeId(event.target.value); setPage(0) }} />
        </div>
        {catalog.isPending && <p role="status">Loading search filters…</p>}
        {catalog.isError && <div role="alert" className="mb-4 text-sm text-red-700">
          <p>Search filters are unavailable.</p>
          <button type="button" className="mt-2 underline" onClick={() => catalog.refetch()}>Retry filters</button>
        </div>}
        {tutorSearch.isPending && <p role="status">Loading tutors…</p>}
        {tutorSearch.isError && <div role="alert" className="mb-4 text-sm text-red-700">
          <p>{tutorSearchErrorMessage(tutorSearch.error)}</p>
          <button type="button" className="mt-2 underline" onClick={() => tutorSearch.refetch()}>Retry tutor search</button>
        </div>}
        {tutorSearch.isSuccess && tutors.length === 0 && <p role="status" className="mt-5 text-sm text-neutral-600">No tutors match these filters.</p>}
        {tutorSearch.isSuccess && tutors.length > 0 && <>
          <div className="grid gap-4 sm:grid-cols-2">{tutors.map(tutor => <Card key={tutor.id}>
            <h2 className="font-semibold">{tutor.profile?.fullName || 'Tutor profile'}</h2>
            {tutor.profile?.bio && <p className="mt-2 text-sm text-neutral-600">{tutor.profile.bio}</p>}
            {tutor.skills?.capabilities?.length > 0 && <p className="mt-2 text-sm text-primary">{tutor.skills.capabilities.map(capability => subjects.find(subject => subject.id === capability.subjectId)?.name ?? 'Subject').join(', ')}</p>}
            {tutor.profile?.modes?.length > 0 && <p className="mt-2 text-sm text-neutral-600">{tutor.profile.modes.join(' · ')}</p>}
            {tutor.profile?.rates?.length > 0 && <p className="mt-2 text-sm text-neutral-600">{tutor.profile.rates.map(rate => `${rate.amount} ${rate.currency} / ${rate.billingUnit.toLowerCase()}`).join(' · ')}</p>}
            {Number.isFinite(tutor.reputation?.averageRating) && <p className="mt-2 text-sm text-neutral-600">Rating {tutor.reputation.averageRating} ({tutor.reputation.reviewCount ?? 0} reviews)</p>}
          </Card>)}</div>
          <nav aria-label="Tutor search pages" className="mt-5 flex items-center gap-3">
            <button type="button" className="underline disabled:opacity-50" disabled={page === 0 || tutorSearch.isFetching} onClick={() => setPage(current => Math.max(0, current - 1))}>Previous</button>
            <span aria-live="polite">Page {(tutorSearch.data.page ?? page) + 1}</span>
            <button type="button" className="underline disabled:opacity-50" disabled={!tutorSearch.data.hasNext || tutorSearch.isFetching} onClick={() => setPage(current => current + 1)}>Next</button>
          </nav>
        </>}
        {tutorSearch.isFetching && tutorSearch.isSuccess && <p role="status">Updating tutor results…</p>}
      </> : <>
        <h1 className="text-3xl font-medium">Post Learning Request</h1>
        <p className="mt-3 text-sm text-neutral-600">Request submission uses the Marketplace API and requires an available API Gateway route.</p>
        {created ? <p role="status" className="mt-5 text-primary">Learning request created.</p>
          : <CreateTutorRequestModal user={account.user} onSuccess={() => { succeeded.current = true; setCreated(true) }} onClose={() => { if (!succeeded.current) navigate(ROUTES.home) }} />}
      </>}
    </main>
  )
}

function tutorSearchErrorMessage(error) {
  const status = error?.response?.status
  if (status === 401) return 'Your session expired. Sign in again to search for tutors.'
  if (status === 403) return 'Your account is not permitted to search for tutors.'
  if (status === 400) return 'Tutor search filters were rejected. Update the filters and try again.'
  if (status === 503) return 'Tutor search is temporarily unavailable. Try again later.'
  return 'Tutors could not be loaded. Check your connection and try again.'
}
