import { api } from '@/shared/api'

const CURRENT_SUBSCRIPTION_PATH = '/api/v1/subscriptions/me'
const PLAN_PATH = `${CURRENT_SUBSCRIPTION_PATH}/plan`
const PLANS = new Set(['FREE', 'PLUS', 'PRO'])
const STATUSES = new Set(['ACTIVE', 'EXPIRED', 'CANCELLED'])

function readSubscription(value) {
  if (!value || typeof value !== 'object'
    || typeof value.id !== 'string'
    || typeof value.userId !== 'string'
    || !PLANS.has(value.plan)
    || !STATUSES.has(value.status)
    || !Number.isSafeInteger(value.quotaLimit) || value.quotaLimit < 0
    || !Number.isSafeInteger(value.quotaConsumed) || value.quotaConsumed < 0
    || typeof value.startedAt !== 'string') {
    throw new Error('Subscription returned an invalid subscription.')
  }
  return value
}

export async function getCurrentSubscription({ signal } = {}) {
  const { data } = await api.get(CURRENT_SUBSCRIPTION_PATH, { signal })
  return readSubscription(data)
}

export async function changeSubscriptionPlan(plan, { signal } = {}) {
  if (!PLANS.has(plan)) throw new Error('Choose a supported subscription plan.')
  const { data } = await api.put(PLAN_PATH, { plan }, { signal })
  return readSubscription(data)
}
