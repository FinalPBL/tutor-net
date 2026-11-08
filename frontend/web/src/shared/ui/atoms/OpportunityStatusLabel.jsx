// eslint-disable-next-line no-unused-vars
import React from 'react'
import { OPPORTUNITY_STATUS } from '@/shared/constants'

const STATUS_LABELS = Object.freeze({
  [OPPORTUNITY_STATUS.OPEN]: 'OPEN',
  [OPPORTUNITY_STATUS.MATCHED]: 'MATCHED',
  [OPPORTUNITY_STATUS.CLOSED]: 'CLOSED',
})

export function OpportunityStatusLabel({ status }) {
  return <>Tutoring opportunity · {STATUS_LABELS[status] ?? STATUS_LABELS[OPPORTUNITY_STATUS.CLOSED]}</>
}
