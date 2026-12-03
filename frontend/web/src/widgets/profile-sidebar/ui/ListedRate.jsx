// eslint-disable-next-line no-unused-vars
import React from 'react'
import { SidebarStatCard } from './SidebarStatCard'

const suffix = { HOUR: 'hour', SESSION: 'session', MONTH: 'month' }
export function ListedRate({ tutor }) {
  const rate = tutor?.rates?.find(item => item.billingUnit === 'HOUR') ?? tutor?.rates?.[0]
  return <SidebarStatCard title={rate ? `${Number(rate.amount).toLocaleString('en-US')} VND / ${suffix[rate.billingUnit] ?? rate.billingUnit}` : 'Rate not added yet'} subtitle="Your listed rate" />
}
