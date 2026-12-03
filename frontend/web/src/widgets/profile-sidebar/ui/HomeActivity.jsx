import { useMyProfile } from '@/entities/profile'
import { Card } from '@/shared/ui'
import { ApplicationOverview } from './ApplicationOverview'
import { ListedRate } from './ListedRate'

export function HomeActivity({ offers }) {
  const profile = useMyProfile()
  return <>
    {offers.isSuccess ? <ApplicationOverview applications={offers.data} /> : <Card padding="compact"><p role="status" className="text-sm text-stone-600">{offers.isPending ? 'Loading application summary…' : 'Application summary unavailable.'}</p></Card>}
    {profile.profile && <ListedRate tutor={profile.profile.tutor} />}
  </>
}
