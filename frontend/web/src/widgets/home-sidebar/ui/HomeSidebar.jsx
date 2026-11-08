import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'

export function HomeSidebar({ opportunities, applications, people, onApply }) {
  return (
    <>
      <RecommendedOpportunities opportunities={opportunities} applications={applications} onApply={onApply} />
      <PeopleYouMayKnow people={people} />
    </>
  )
}
