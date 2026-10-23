// eslint-disable-next-line no-unused-vars
import React from 'react'
import { OFFER_STATUS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { pluralize } from '@/shared/utils'
import { SidebarStatCard } from '@/widgets/profile-sidebar/ui/SidebarStatCard'

export function ApplicationsSummaryCard({ applications, active = false }) {
  const pendingCount = applications.filter(application => application.status === OFFER_STATUS.PENDING).length
  return <SidebarStatCard title="Your Applications" subtitle={pluralize(pendingCount, 'pending offer', 'pending offers', 'No pending offers')} count={applications.length} active={active} linkTarget={ROUTES.myApplications} />
}
