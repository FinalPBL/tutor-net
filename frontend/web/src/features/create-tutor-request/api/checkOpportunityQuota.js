import { getOpportunities } from '@/entities/opportunity'
import { FREE_MONTHLY_REQUEST_LIMIT, SUBSCRIPTION_PLANS, QUOTA_EXCEEDED } from '@/features/create-tutor-request/model/constants'

const reservations = new Map()
const currentMonth = date => [date.getFullYear(), date.getMonth()].join('-')

// The reservation contract stays the same when a server owns the quota.
export async function checkOpportunityQuota(user, { now = new Date() } = {}) {
  const month = currentMonth(now)
  const key = user.id + ':' + month
  const used = getOpportunities().filter(item =>
    item.createdBy === user.id && currentMonth(new Date(item.createdAt)) === month).length
  const pending = [...reservations.values()].filter(item => item === key).length
  const plan = user.subscription?.plan ?? SUBSCRIPTION_PLANS.FREE
  if (plan === SUBSCRIPTION_PLANS.FREE && used + pending >= FREE_MONTHLY_REQUEST_LIMIT) {
    const error = new Error('Your Free plan allows ' + FREE_MONTHLY_REQUEST_LIMIT + ' requests per month. Upgrade to create more.')
    error.code = QUOTA_EXCEEDED
    throw error
  }
  const id = crypto.randomUUID()
  reservations.set(id, key)
  let status = 'reserved'
  return {
    id,
    get status() { return status },
    commit() { if (status === 'reserved') { reservations.delete(id); status = 'committed' } },
    release() { if (status === 'reserved') { reservations.delete(id); status = 'released' } },
  }
}
