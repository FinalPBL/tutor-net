import { Link, useNavigate, useParams } from 'react-router-dom'
import { formatLocation, getProfileErrorMessage, initialsOf, useAvatarImage, usePublicLearner } from '@/entities/profile'
import { ROUTES } from '@/shared/config'
import { Avatar, Badge, Card, PillButton } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import logo from '@/shared/assets/logo.png'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

// Public learner profile (Profile GET /api/v1/learners/{id}): 404 until the learner profile is complete.
export function PublicLearnerProfilePage() {
  const { userId } = useParams()
  const navigate = useNavigate()
  const valid = UUID.test(userId ?? '')
  const query = usePublicLearner(valid ? userId : null)
  const data = query.data
  const avatar = useAvatarImage(data ? { avatarUrl: data.avatarUrl, updatedAt: null } : null)
  const notFound = !valid || query.error?.response?.status === 404
  return <>
    <AppHeader logoSrc={logo} />
    <main className="profile-presentation mx-auto grid max-w-4xl gap-4 px-4 py-6 sm:gap-5 sm:px-6 sm:py-10">
      <div><PillButton onClick={() => navigate(-1)}>Back</PillButton></div>
      {notFound ? <Card><h1 className="text-2xl font-semibold">Learner profile not available</h1><p className="mt-2 text-sm text-neutral-600">This learner has not published a complete profile yet.</p><Link to={ROUTES.home} className="mt-3 inline-block text-sm font-semibold text-primary underline">Back to Home</Link></Card>
        : query.isPending ? <p role="status" className="text-sm text-neutral-600">Loading learner profile…</p>
          : query.isError ? <div role="alert" className="text-sm text-red-600"><p>{getProfileErrorMessage(query.error)}</p><PillButton className="mt-3" onClick={() => query.refetch()}>Try again</PillButton></div>
            : <>
              <Card>
                <div className="flex flex-wrap items-center gap-5">
                  <Avatar initials={initialsOf(data.fullName)} name={data.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />
                  <div className="min-w-0 flex-1">
                    <h1 className="break-words text-2xl font-semibold">{data.fullName}</h1>
                    {data.location && <p className="mt-1 text-sm text-neutral-600">{formatLocation(data.location)}</p>}
                    <div className="mt-3 flex flex-wrap gap-2"><Badge>Learner</Badge>{data.learner?.currentGrade && <Badge>{data.learner.currentGrade}</Badge>}</div>
                  </div>
                </div>
                {data.bio && <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{data.bio}</p>}
              </Card>
              {data.educations?.length > 0 && <Card><h2 className="text-xl font-semibold">Education</h2><ul className="mt-4 divide-y divide-stone-200">{data.educations.map(item => <li key={item.id} className="py-3 text-sm"><p className="font-medium text-stone-900">{item.institutionName}</p>{(item.degree || item.fieldOfStudy) && <p className="text-stone-600">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p>}</li>)}</ul></Card>}
            </>}
    </main>
  </>
}
