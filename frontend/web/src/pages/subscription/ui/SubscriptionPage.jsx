import { useCallback, useEffect, useState } from 'react'
import { changeSubscriptionPlan, getCurrentSubscription } from '@/entities/subscription'
import { getCurrentUser } from '@/entities/user'
import { Card, PillButton } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'

const PLANS = ['FREE', 'PLUS', 'PRO']

export function SubscriptionPage() {
  const user = getCurrentUser()
  const [subscription, setSubscription] = useState(null)
  const [selectedPlan, setSelectedPlan] = useState('')
  const [status, setStatus] = useState('loading')
  const [loadError, setLoadError] = useState('')
  const [saveError, setSaveError] = useState('')
  const [saveMessage, setSaveMessage] = useState('')
  const [isSaving, setIsSaving] = useState(false)
  const [retryCount, setRetryCount] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    getCurrentSubscription({ signal: controller.signal })
      .then(current => {
        if (!active) return
        setSubscription(current)
        setSelectedPlan(current.plan)
        setStatus('ready')
      })
      .catch(() => {
        if (!active) return
        setLoadError('Subscription details are unavailable right now.')
        setStatus('error')
      })
    return () => {
      active = false
      controller.abort()
    }
  }, [retryCount])

  const retry = useCallback(() => {
    setStatus('loading')
    setLoadError('')
    setRetryCount(value => value + 1)
  }, [])

  async function savePlan(event) {
    event.preventDefault()
    if (!subscription || isSaving || !PLANS.includes(selectedPlan) || selectedPlan === subscription.plan) return
    setIsSaving(true)
    setSaveError('')
    setSaveMessage('')
    try {
      const updated = await changeSubscriptionPlan(selectedPlan)
      setSubscription(updated)
      setSelectedPlan(updated.plan)
      setSaveMessage('Subscription plan updated.')
    } catch {
      setSaveError('We could not update your subscription plan. Please try again.')
    } finally {
      setIsSaving(false)
    }
  }

  const content = status === 'loading'
    ? <Card><p role="status" className="text-sm text-stone-600">Loading subscription…</p></Card>
    : status === 'error'
      ? <Card>
        <p role="alert" className="text-sm text-red-700">{loadError}</p>
        <PillButton className="mt-4" onClick={retry}>Retry</PillButton>
      </Card>
      : <Card className="space-y-5">
        <header>
          <h1 className="text-xl font-semibold text-stone-900">Subscription</h1>
          <p className="mt-1 text-sm text-stone-600">Review your current plan and included quota.</p>
        </header>
        <dl className="grid gap-3 text-sm sm:grid-cols-2">
          <div><dt className="text-stone-500">Current plan</dt><dd className="font-semibold text-stone-900"><strong>{subscription.plan}</strong></dd></div>
          <div><dt className="text-stone-500">Status</dt><dd className="font-semibold text-stone-900">{subscription.status}</dd></div>
          <div><dt className="text-stone-500">Offer quota</dt><dd className="font-semibold text-stone-900">{subscription.quotaConsumed} of {subscription.quotaLimit} used</dd></div>
          <div><dt className="text-stone-500">Started</dt><dd className="font-semibold text-stone-900">{subscription.startedAt}</dd></div>
          <div><dt className="text-stone-500">Expires</dt><dd className="font-semibold text-stone-900">{subscription.expiresAt ?? 'Not provided'}</dd></div>
        </dl>
        <form onSubmit={savePlan} className="space-y-3 border-t border-stone-200 pt-5">
          <label htmlFor="subscription-plan" className="block text-sm font-medium text-stone-800">Subscription plan</label>
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
            <select id="subscription-plan" className="min-h-11 rounded-lg border border-stone-300 bg-white px-3 text-sm text-stone-900" value={selectedPlan} disabled={isSaving} onChange={event => { setSelectedPlan(event.target.value); setSaveError(''); setSaveMessage('') }}>
              {PLANS.map(plan => <option value={plan} key={plan}>{plan}</option>)}
            </select>
            <PillButton type="submit" variant="solid" disabled={isSaving || selectedPlan === subscription.plan}>{isSaving ? 'Saving…' : 'Save plan'}</PillButton>
          </div>
          {saveError && <p role="alert" className="text-sm text-red-700">{saveError}</p>}
          {saveMessage && <p role="status" className="text-sm text-green-700">{saveMessage}</p>}
        </form>
      </Card>

  return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} />}
    center={content}
  />
}
