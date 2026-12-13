import { useState } from 'react'
import { readWebPushConfig } from '../model/webPushFirebaseAdapter'
import { useWebPushState, webPushLifecycle } from '../model/webPushRuntime'

export function WebPushControl() {
  const state = useWebPushState()
  const [working, setWorking] = useState(false)
  const configured = Boolean(readWebPushConfig())
  async function run(action) {
    setWorking(true)
    try { await action() } finally { setWorking(false) }
  }

  return <section className="mx-5 my-3 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-stone-200 bg-stone-50 p-4" aria-label="Push notification settings">
    <div>
      <h2 className="text-sm font-semibold text-stone-900">Push notifications</h2>
      <p className="mt-1 text-sm text-stone-600" role="status">
        {!configured ? 'Push notifications are not configured for this deployment.'
          : state.status === 'enabled' ? 'Enabled on this browser.'
            : state.status === 'denied' ? 'Permission is blocked in browser settings.'
              : state.error || (state.status === 'permission-required' ? 'Choose enable to allow notifications.' : 'Optional browser alerts for new notifications.')}
      </p>
      {state.error && state.status !== 'unavailable' && <p role="alert" className="mt-1 text-sm text-red-700">{state.error}</p>}
    </div>
    {configured && (state.status === 'enabled'
      ? <button type="button" className="notifications-read-action" disabled={working} onClick={() => run(() => webPushLifecycle.disable())}>{working ? 'Updating…' : 'Disable'}</button>
      : <button type="button" className="notifications-read-action" disabled={working || state.status === 'enabling'} onClick={() => run(() => webPushLifecycle.enable())}>{working || state.status === 'enabling' ? 'Enabling…' : state.status === 'error' ? 'Retry' : 'Enable'}</button>)}
  </section>
}
