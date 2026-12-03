import { Link, useNavigate, useParams } from 'react-router-dom'
import { describeCatalogRef, splitTeachingPairs, useSkillCatalog, useSkillLookup, useTutorCapability } from '@/entities/skill'
import { formatLocation, getProfileErrorMessage, initialsOf, useAvatarImage, usePublicTutor, useSessionUserId } from '@/entities/profile'
import { CERTIFICATE_STATUS_LABELS, VERIFICATION_COPY, formatApiTeachingMode, formatExperienceDates, formatRate, formatTeachingAreas } from '@/features/edit-tutor-profile'
import { ROUTES } from '@/shared/config'
import { Avatar, Badge, PillButton } from '@/shared/ui'
import { ProfileBackLink, ProfileFacts, ProfileHero, ProfilePageShell, ProfileSection, ProfileUnavailable } from '@/widgets/profile-page'
import { AppHeader } from '@/widgets/app-header'
import logo from '@/shared/assets/logo.png'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

const Section = ProfileSection

// Public tutor profile (Profile GET /api/v1/tutors/{id} + Skill teaching pairs). A 404 does not say
// why (not published, no tutor profile, no such user), so the page stays neutral.
export function PublicTutorProfilePage() {
  const { userId } = useParams()
  const navigate = useNavigate()
  const sessionUserId = useSessionUserId()
  const valid = UUID.test(userId ?? '')
  const query = usePublicTutor(valid ? userId : null)
  const capability = useTutorCapability(valid ? userId : null)
  const lookup = useSkillLookup()
  const skillCatalog = useSkillCatalog({ activeOnly: false })
  const data = query.data
  const avatar = useAvatarImage(data ? { avatarUrl: data.avatarUrl, updatedAt: null } : null)
  const tutor = data?.tutor
  const notFound = !valid || query.error?.response?.status === 404
  const { subjectIds, gradeIds } = splitTeachingPairs(capability.data)
  const names = (ids, catalog, noun) => (catalog ? ids.map(id => describeCatalogRef(catalog, id, noun).label).join(', ') : '')

  const own = sessionUserId === userId
  return (
    <ProfilePageShell header={<AppHeader logoSrc={logo} />} back={<ProfileBackLink onClick={() => navigate(-1)}>Back</ProfileBackLink>}>
      {notFound ? <ProfileUnavailable
        title="Tutor profile not available"
        text={own ? 'Other users can’t see your tutor profile right now. Review your tutor details on My Profile.' : undefined}
        action={own && <Link to={ROUTES.me} className="text-sm font-semibold text-primary underline-offset-4 hover:underline">Go to My Profile</Link>} />
        : query.isPending ? <p role="status" className="text-sm text-stone-500">Loading tutor profile…</p>
          : query.isError ? <div role="alert" className="text-sm text-red-600"><p>{getProfileErrorMessage(query.error)}</p><PillButton className="mt-3" onClick={() => query.refetch()}>Try again</PillButton></div>
            : <>
              <ProfileHero
                avatar={<Avatar initials={initialsOf(data.fullName)} name={data.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />}
                name={data.fullName}
                meta={data.location ? formatLocation(data.location) : null}
                badges={<><Badge>Tutor</Badge>{VERIFICATION_COPY[tutor?.verificationStatus] && <Badge>{VERIFICATION_COPY[tutor.verificationStatus].label}</Badge>}</>}
              >
                {data.bio && <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{data.bio}</p>}
              </ProfileHero>
              <Section title="Teaching">
                <ProfileFacts fields={[
                  ['Years of experience', tutor?.experienceYears == null ? '' : String(tutor.experienceYears)],
                  ['Teaching mode', formatApiTeachingMode(tutor?.teachingMode)],
                  ['Teaching areas', formatTeachingAreas(tutor?.teachingAreas)],
                  ['Rates', (tutor?.rates ?? []).map(formatRate).join(' · ')],
                  ['Subjects', capability.isError ? 'Unavailable right now' : names(subjectIds, lookup.subjects, 'subject')],
                  ['Grades', capability.isError ? 'Unavailable right now' : names(gradeIds, lookup.grades, 'grade')],
                  ['Skills', capability.isError ? 'Unavailable right now' : (capability.data?.skillIds ?? []).map(id => skillCatalog.data?.find(item => item.id === id)?.name).filter(Boolean).join(', ')],
                ].map(([label, value]) => ({ label, value }))} />
              </Section>
              {tutor?.experiences?.length > 0 && <Section title="Experience"><ul className="divide-y divide-stone-200">{tutor.experiences.map(item => <li key={item.id} className="py-3 text-sm"><p className="font-medium text-stone-900">{item.title}</p>{item.organization && <p className="text-stone-600">{item.organization}</p>}{formatExperienceDates(item) && <p className="text-xs text-stone-500">{formatExperienceDates(item)}</p>}{item.description && <p className="mt-1 whitespace-pre-wrap break-words text-stone-700">{item.description}</p>}</li>)}</ul></Section>}
              {tutor?.certificates?.length > 0 && <Section title="Certificates"><ul className="divide-y divide-stone-200">{tutor.certificates.map(item => <li key={item.id} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm"><div><p className="font-medium text-stone-900">{item.certificateName}</p>{item.issuer && <p className="text-stone-600">{item.issuer}</p>}</div><Badge>{CERTIFICATE_STATUS_LABELS[item.verificationStatus] ?? 'Status unavailable'}</Badge></li>)}</ul></Section>}
              {data.educations?.length > 0 && <Section title="Education"><ul className="divide-y divide-stone-200">{data.educations.map(item => <li key={item.id} className="py-3 text-sm"><p className="font-medium text-stone-900">{item.institutionName}</p>{(item.degree || item.fieldOfStudy) && <p className="text-stone-600">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p>}</li>)}</ul></Section>}
            </>}
    </ProfilePageShell>
  )
}
