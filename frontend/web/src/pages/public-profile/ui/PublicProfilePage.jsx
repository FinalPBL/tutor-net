import { Link, useParams } from 'react-router-dom'
import { useAvatarImage } from '@/entities/profile'
import { usePublicProfile } from '@/entities/profile/model/publicProfileQueries'
import { ROUTES } from '@/shared/config'
import { Avatar, Card } from '@/shared/ui'

const describeLocation = location => [location?.district, location?.province].filter(Boolean).join(', ')
const describeRange = (start, end) => [start, end].filter(Boolean).join(' – ')
const label = value => value?.toLowerCase().replaceAll('_', ' ')

function Section({ title, children }) {
  return <Card>
    <section className="space-y-3">
      <h2 className="text-lg font-semibold text-stone-900">{title}</h2>
      {children}
    </section>
  </Card>
}

function Entries({ title, items, describe }) {
  if (!items?.length) return null
  return <Section title={title}>
    <ul className="divide-y divide-stone-100">
      {items.map(item => {
        const [heading, detail, description] = describe(item)
        return <li key={item.id} className="space-y-1 py-3 first:pt-0 last:pb-0">
          <p className="font-medium text-stone-900">{heading}</p>
          {detail && <p className="text-sm text-stone-600">{detail}</p>}
          {description && <p className="whitespace-pre-wrap break-words text-sm text-stone-700">{description}</p>}
        </li>
      })}
    </ul>
  </Section>
}

function TutorProfileSections({ profile }) {
  const tutor = profile.tutor ?? {}
  const location = describeLocation(profile.location)
  const areas = tutor.teachingAreas?.map(describeLocation).filter(Boolean) ?? []
  const formatRate = amount => new Intl.NumberFormat('vi-VN', {
    ...(tutor.currency ? { style: 'currency', currency: tutor.currency } : {}),
  }).format(amount)

  return <>
    {profile.bio && <Section title="About"><p className="whitespace-pre-wrap break-words text-stone-700">{profile.bio}</p></Section>}
    <Section title="Teaching">
      <dl className="grid gap-3 text-sm sm:grid-cols-2">
        {tutor.experienceYears != null && <div><dt className="text-stone-600">Teaching experience</dt><dd>{tutor.experienceYears} years</dd></div>}
        {tutor.teachingMode && <div><dt className="text-stone-600">Teaching mode</dt><dd className="capitalize">{label(tutor.teachingMode)}</dd></div>}
        {tutor.verificationStatus && <div><dt className="text-stone-600">Verification</dt><dd className="capitalize">{label(tutor.verificationStatus)}</dd></div>}
        {location && <div><dt className="text-stone-600">Location</dt><dd>{location}</dd></div>}
        {areas.length > 0 && <div className="sm:col-span-2"><dt className="text-stone-600">Teaching areas</dt><dd>{areas.join(' · ')}</dd></div>}
      </dl>
    </Section>
    <Entries title="Education" items={profile.educations} describe={item => [
      item.institutionName,
      [item.degree, item.fieldOfStudy, describeRange(item.startYear, item.endYear)].filter(Boolean).join(' · '),
      item.description,
    ]} />
    <Entries title="Experience" items={tutor.experiences} describe={item => [
      item.title, [item.organization, describeRange(item.startDate, item.endDate)].filter(Boolean).join(' · '), item.description,
    ]} />
    <Entries title="Certificates" items={tutor.certificates} describe={item => [
      item.certificateName, [item.issuer, label(item.verificationStatus)].filter(Boolean).join(' · '),
    ]} />
    <Entries title="Rates" items={tutor.rates} describe={item => [
      formatRate(item.amount), item.billingUnit ? 'Per ' + label(item.billingUnit) : '',
    ]} />
  </>
}

export function PublicProfilePage() {
  const { userId } = useParams()
  const profile = usePublicProfile(userId)
  const avatar = useAvatarImage(profile.isSuccess ? profile.data : null)
  const tutor = profile.data?.role === 'TUTOR'

  return <main className="mx-auto max-w-3xl space-y-4 px-4 py-6 sm:px-6">
    <Link to={ROUTES.home} className="inline-block text-sm font-medium text-primary hover:underline">Back to Feed</Link>
    {profile.isPending && <p role="status">Loading profile…</p>}
    {profile.isError && <p role="alert">{[403, 404].includes(profile.error?.response?.status) ? 'This profile is unavailable.' : 'Could not load the profile.'}</p>}
    {profile.isSuccess && <>
      <Card>
        <header className="flex items-center gap-4 py-2">
          <Avatar name={profile.data.fullName ?? ''} size="profile" {...avatar} />
          <div className="min-w-0">
            <h1 className="break-words text-2xl font-semibold text-stone-900 sm:text-3xl">{profile.data.fullName || 'TutorNET member'}</h1>
            <p className="mt-1 text-sm text-stone-600">{tutor ? 'Tutor' : 'Learner'}</p>
          </div>
        </header>
      </Card>
      {tutor && <TutorProfileSections profile={profile.data} />}
    </>}
  </main>
}
