// eslint-disable-next-line no-unused-vars
import React from 'react'
import { OFFER_STATUS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { SidebarStatCard } from '@/widgets/profile-sidebar/ui/SidebarStatCard'

export function ApplicationsSummaryCard({ applications, active = false }) {
  const pendingCount = (applications ?? []).filter(application => application.status === OFFER_STATUS.PENDING).length
  const pendingLabel = pendingCount > 0 ? `${pendingCount} pending` : undefined
  return <SidebarStatCard title="My Applications" subtitle={pendingLabel} count={applications?.length} active={active} linkTarget={ROUTES.myApplications} density="compact" />
}
