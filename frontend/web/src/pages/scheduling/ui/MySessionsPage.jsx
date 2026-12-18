import { useInfiniteQuery } from '@tanstack/react-query'
import { getMySessionsPage, schedulingErrorMessage, SESSION_PAGE_SIZE } from '@/entities/scheduling'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { Card, PageHeaderCard } from '@/shared/ui'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import logoSrc from '@/shared/assets/logo.png'

function sessionTime(session) {
  const date = new Date(session.startsAt)
  if (Number.isNaN(date.getTime())) return 'Time unavailable'
  try {
    return new Intl.DateTimeFormat('en-GB', {
      dateStyle: 'medium', timeStyle: 'short', timeZone: session.timeZone || 'Asia/Ho_Chi_Minh',
    }).format(date)
  } catch {
    return new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'UTC' }).format(date)
  }
}

function sessionStatus(status) {
  return typeof status === 'string' ? status.toLowerCase().replaceAll('_', ' ').replace(/^\w/, char => char.toUpperCase()) : 'Status unavailable'
}

function SessionRow({ session, actorId, number }) {
  const participant = session.tutorUserId === actorId ? 'Learner session' : session.learnerUserId === actorId ? 'Tutor session' : 'Session participant'
  return (
    <li className="rounded-xl border border-stone-200 p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="font-semibold text-stone-900">Session {number}</h3>
          <p className="mt-1 text-sm text-stone-600">{participant}</p>
          <time className="mt-2 block text-sm text-stone-700" dateTime={session.startsAt}>{sessionTime(session)}</time>
        </div>
        <span className="rounded-full bg-stone-100 px-3 py-1 text-xs font-semibold text-stone-700">{sessionStatus(session.status)}</span>
      </div>
    </li>
  )
}

export function MySessionsPage() {
  const actorId = useSessionUserId()
  const sessionsQuery = useInfiniteQuery({
    queryKey: ['scheduling', 'sessions', actorId],
    queryFn: ({ pageParam, signal }) => getMySessionsPage({ page: pageParam, size: SESSION_PAGE_SIZE, signal }),
    initialPageParam: 0,
    getNextPageParam: lastPage => lastPage.hasNext ? lastPage.page + 1 : undefined,
    enabled: Boolean(actorId),
    retry: false,
  })
  const pages = sessionsQuery.data?.pages ?? []
  const sessions = pages.flatMap(page => page.items)
  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.SESSIONS} />

  return (
    <HomeLayout header={header} center={
      <div className="space-y-4">
        <PageHeaderCard title="My sessions" subtitle="View sessions associated with your signed-in account." />
        <Card>
          {!actorId ? <p role="status" className="text-sm text-stone-600">Your session is unavailable. Sign in again to view sessions.</p>
            : sessionsQuery.isPending ? <p role="status" className="text-sm text-stone-600">Loading sessions…</p>
              : sessionsQuery.isError && !pages.length ? <div role="alert" className="space-y-3">
                <p className="text-sm text-red-700">{schedulingErrorMessage(sessionsQuery.error)}</p>
                <button type="button" className="rounded-lg border border-stone-300 px-3 py-2 text-sm font-medium" onClick={() => sessionsQuery.refetch()}>Try again</button>
              </div>
                : !sessions.length ? <p className="text-sm text-stone-600">No sessions yet.</p>
                  : <>
                    <ol className="space-y-3">
                      {sessions.map((session, index) => <SessionRow key={session.id} session={session} actorId={actorId} number={index + 1} />)}
                    </ol>
                    {sessionsQuery.isFetchNextPageError && <p role="alert" className="mt-3 text-sm text-red-700">{schedulingErrorMessage(sessionsQuery.error)}</p>}
                    {sessionsQuery.hasNextPage && <button type="button" className="mt-4 rounded-lg border border-stone-300 px-4 py-2 text-sm font-medium disabled:opacity-50"
                      disabled={sessionsQuery.isFetchingNextPage} onClick={() => sessionsQuery.fetchNextPage()}>
                      {sessionsQuery.isFetchingNextPage ? 'Loading sessions…' : sessionsQuery.isFetchNextPageError ? 'Try loading more' : 'Load more sessions'}
                    </button>}
                  </>}
        </Card>
      </div>
    } />
  )
}
