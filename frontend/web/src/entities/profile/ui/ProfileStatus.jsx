import { PillButton } from '@/shared/ui'
import { getProfileErrorMessage } from '@/entities/profile/model/profileErrors'

// Loading, provisioning, offline and error states of useMyProfile(). Renders nothing once loaded.
// Provisioning (PROFILE_NOT_READY) is retried for a bounded time, then shown as an error.
export function ProfileStatus({ query, className = '' }) {
  if (query.profile) return null
  if (query.provisioning && !query.isError) return <p role="status" data-profile-state="provisioning" className={`text-sm text-neutral-600 ${className}`}>Setting up your profile… This usually takes a few seconds.</p>
  if (query.isError) {
    return <div role="alert" data-profile-state="error" className={`text-sm text-red-600 ${className}`}>
      <p>{getProfileErrorMessage(query.error)}</p>
      <PillButton className="mt-3 min-h-11 px-5" onClick={() => query.refetch()}>Try again</PillButton>
    </div>
  }
  if (query.fetchStatus === 'paused') {
    return <div role="status" data-profile-state="offline" className={`text-sm text-neutral-600 ${className}`}>
      <p>You appear to be offline. Your profile loads when the connection is back.</p>
      <PillButton className="mt-3 min-h-11 px-5" onClick={() => query.refetch()}>Try again</PillButton>
    </div>
  }
  return <p role="status" data-profile-state="loading" className={`text-sm text-neutral-600 ${className}`}>Loading your profile…</p>
}
