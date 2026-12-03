import { Link, useParams } from 'react-router-dom'
import { useAvatarImage } from '@/entities/profile'
import { usePublicProfile } from '@/entities/profile/model/publicProfileQueries'
import { ROUTES } from '@/shared/config'
import { Avatar, Card } from '@/shared/ui'

export function PublicProfilePage() {
  const { userId } = useParams()
  const profile = usePublicProfile(userId)
  const avatar = useAvatarImage(profile.data)
  return <main className="mx-auto max-w-2xl space-y-4 p-6">
    <Link to={ROUTES.home} className="text-primary underline">Back to Feed</Link>
    {profile.isPending && <p role="status">Loading profile…</p>}
    {profile.isError && <p role="alert">{[403, 404].includes(profile.error?.response?.status) ? 'This profile is unavailable.' : 'Could not load the profile.'}</p>}
    {profile.isSuccess && <Card>
      <div className="flex items-center gap-4">
        <Avatar name={profile.data.fullName ?? ''} size="profile" {...avatar} />
        <div>
          <h1 className="text-2xl font-semibold">{profile.data.fullName || 'TutorNET member'}</h1>
          <p>{profile.data.role === 'TUTOR' ? 'Tutor' : 'Learner'}</p>
        </div>
      </div>
      {profile.data.role === 'TUTOR' && <div className="mt-4 space-y-2">
        {profile.data.bio && <p className="whitespace-pre-wrap">{profile.data.bio}</p>}
        {profile.data.tutor?.experienceYears != null && <p>{profile.data.tutor.experienceYears} years of teaching experience</p>}
      </div>}
    </Card>}
  </main>
}
