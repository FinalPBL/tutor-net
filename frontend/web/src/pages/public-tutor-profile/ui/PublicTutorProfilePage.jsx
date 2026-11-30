import { Link, useNavigate, useParams } from 'react-router-dom'
import { describeCatalogRef, splitTeachingPairs, useSkillCatalog, useSkillLookup, useTutorCapability } from '@/entities/skill'
import { formatLocation, getProfileErrorMessage, initialsOf, useAvatarImage, usePublicTutor, useSessionUserId } from '@/entities/profile'
import { CERTIFICATE_STATUS_LABELS, VERIFICATION_COPY, formatApiTeachingMode, formatExperienceDates, formatRate, formatTeachingAreas } from '@/features/edit-tutor-profile'
import { ROUTES } from '@/shared/config'
import { Avatar, Badge, Card, PillButton } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import logo from '@/shared/assets/logo.png'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

function Section({ title, children }) {
  return <Card><h2 className="text-xl font-semibold">{title}</h2><div className="mt-4">{children}</div></Card>
}

// Public tutor profile (Profile GET /api/v1/tutors/{id} + Skill teaching pairs). The Profile
// Service answers 404 until the tutor profile is complete (visibility PUBLIC).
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

  return <>
    <AppHeader logoSrc={logo} />
    <main className="profile-presentation mx-auto grid max-w-4xl gap-4 px-4 py-6 sm:gap-5 sm:px-6 sm:py-10">
      <div><PillButton onClick={() => navigate(-1)}>Back</PillButton></div>
      {notFound ? <Card><h1 className="text-2xl font-semibold">Tutor profile not available</h1><p className="mt-2 text-sm text-neutral-600">{sessionUserId === userId ? 'Your tutor profile is not public yet. Add your full name, years of experience and teaching mode on My Profile.' : 'This tutor has not published a complete profile yet.'}</p>{sessionUserId === userId && <Link to={ROUTES.me} className="mt-3 inline-block text-sm font-semibold text-primary underline">Go to My Profile</Link>}</Card>
        : query.isPending ? <p role="status" className="text-sm text-neutral-600">Loading tutor profile…</p>
          : query.isError ? <div role="alert" className="text-sm text-red-600"><p>{getProfileErrorMessage(query.error)}</p><PillButton className="mt-3" onClick={() => query.refetch()}>Try again</PillButton></div>
            : <>
              <Card>
                <div className="flex flex-wrap items-center gap-5">
                  <Avatar initials={initialsOf(data.fullName)} name={data.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="profile" />
                  <div className="min-w-0 flex-1">
                    <h1 className="break-words text-2xl font-semibold">{data.fullName}</h1>
                    {data.location && <p className="mt-1 text-sm text-neutral-600">{formatLocation(data.location)}</p>}
                    <div className="mt-3 flex flex-wrap gap-2"><Badge>Tutor</Badge>{VERIFICATION_COPY[tutor?.verificationStatus] && <Badge>{VERIFICATION_COPY[tutor.verificationStatus].label}</Badge>}</div>
                  </div>
                </div>
                {data.bio && <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-800">{data.bio}</p>}
              </Card>
              <Section title="Teaching">
                <dl className="grid gap-4 text-sm sm:grid-cols-2">{[
                  ['Years of experience', tutor?.experienceYears == null ? '' : String(tutor.experienceYears)],
                  ['Teaching mode', formatApiTeachingMode(tutor?.teachingMode)],
                  ['Teaching areas', formatTeachingAreas(tutor?.teachingAreas)],
                  ['Rates', (tutor?.rates ?? []).map(formatRate).join(' · ')],
                  ['Subjects', capability.isError ? 'Unavailable right now' : names(subjectIds, lookup.subjects, 'subject')],
                  ['Grades', capability.isError ? 'Unavailable right now' : names(gradeIds, lookup.grades, 'grade')],
                  ['Skills', capability.isError ? 'Unavailable right now' : (capability.data?.skillIds ?? []).map(id => skillCatalog.data?.find(item => item.id === id)?.name).filter(Boolean).join(', ')],
                ].map(([label, value]) => <div key={label} className="min-w-0"><dt className="text-neutral-500">{label}</dt><dd className="mt-1 break-words">{value || 'Not added yet'}</dd></div>)}</dl>
              </Section>
              {tutor?.experiences?.length > 0 && <Section title="Experience"><ul className="divide-y divide-stone-200">{tutor.experiences.map(item => <li key={item.id} className="py-3 text-sm"><p className="font-medium text-stone-900">{item.title}</p>{item.organization && <p className="text-stone-600">{item.organization}</p>}{formatExperienceDates(item) && <p className="text-xs text-stone-500">{formatExperienceDates(item)}</p>}{item.description && <p className="mt-1 whitespace-pre-wrap break-words text-stone-700">{item.description}</p>}</li>)}</ul></Section>}
              {tutor?.certificates?.length > 0 && <Section title="Certificates"><ul className="divide-y divide-stone-200">{tutor.certificates.map(item => <li key={item.id} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm"><div><p className="font-medium text-stone-900">{item.certificateName}</p>{item.issuer && <p className="text-stone-600">{item.issuer}</p>}</div><Badge>{CERTIFICATE_STATUS_LABELS[item.verificationStatus] ?? 'Status unavailable'}</Badge></li>)}</ul></Section>}
              {data.educations?.length > 0 && <Section title="Education"><ul className="divide-y divide-stone-200">{data.educations.map(item => <li key={item.id} className="py-3 text-sm"><p className="font-medium text-stone-900">{item.institutionName}</p>{(item.degree || item.fieldOfStudy) && <p className="text-stone-600">{[item.degree, item.fieldOfStudy].filter(Boolean).join(' · ')}</p>}</li>)}</ul></Section>}
            </>}
    </main>
  </>
}
