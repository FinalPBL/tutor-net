import { ProfileItem } from '@/shared/ui'
import { useNavigate, useParams } from 'react-router-dom'
import { formatLocation, getProfileErrorMessage, initialsOf, useAvatarImage, usePublicLearner } from '@/entities/profile'
import { Avatar, Badge, ProfileButton } from '@/shared/ui'
import { ProfileBackLink, ProfileHero, ProfilePageShell, ProfileRoleBadges, ProfileSection, ProfileUnavailable } from '@/widgets/profile-page'
import { AppHeader } from '@/widgets/app-header'
import logo from '@/shared/assets/logo.png'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

// Public learner profile (Profile GET /api/v1/learners/{id}). A 404 does not say why, so the page
// stays neutral.
export function PublicLearnerProfilePage() {
  const { userId } = useParams()
  const navigate = useNavigate()
  const valid = UUID.test(userId ?? '')
  const query = usePublicLearner(valid ? userId : null)
  const data = query.data
  const avatar = useAvatarImage(data ? { avatarUrl: data.avatarUrl, updatedAt: null } : null)
  const notFound = !valid || query.error?.response?.status === 404
  return (
    <ProfilePageShell header={<AppHeader logoSrc={logo} />} back={<ProfileBackLink onClick={() => navigate(-1)}>Back</ProfileBackLink>}>
      {notFound ? <ProfileUnavailable title="Learner profile not available" />
        : query.isPending ? <p role="status" className="text-sm text-stone-500">Loading learner profile…</p>
          : query.isError ? <div role="alert" className="text-sm text-red-600"><p>{getProfileErrorMessage(query.error)}</p><ProfileButton className="mt-3" onClick={() => query.refetch()}>Try again</ProfileButton></div>
            : <>
              <ProfileHero
                avatar={<Avatar initials={initialsOf(data.fullName)} name={data.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
                name={data.fullName}
                meta={data.location ? formatLocation(data.location) : null}
                badges={<ProfileRoleBadges roles={['LEARNER']}>{data.learner?.currentGrade && <Badge>{data.learner.currentGrade}</Badge>}</ProfileRoleBadges>}
              >
                {data.bio && <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{data.bio}</p>}
              </ProfileHero>
              {data.educations?.length > 0 && <ProfileSection title="Education"><ul className="divide-y divide-stone-200">{data.educations.map(item => <ProfileItem key={item.id}><div className="min-w-0"><p className="font-medium text-stone-900">{item.institutionName}</p>{(item.degree || item.fieldOfStudy) && <p className="text-stone-600">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p>}</div></ProfileItem>)}</ul></ProfileSection>}
            </>}
    </ProfilePageShell>
  )
}
