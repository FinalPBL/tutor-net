import { getCurrentUser } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { Card, RequestSkeleton } from '@/shared/ui'

export function OpportunityDetailSkeleton() {
  return (
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} activeId={NAV_IDS.REQUESTS} userInitials={getCurrentUser().initials} />}
      left={<Card className="h-96 animate-pulse bg-stone-50" />}
      center={<RequestSkeleton variant="detail" />}
      right={<Card className="h-32 animate-pulse bg-stone-50" />}
    />
  )
}
