import { PillButton } from '@/shared/ui'
import { getProfileErrorMessage } from '@/entities/profile/model/profileErrors'

// Loading, provisioning and error states of useMyProfile(). Renders nothing once loaded.
export function ProfileStatus({ query, className = '' }) {
  if (query.profile) return null
  if (query.provisioning && !query.isError) return <p role="status" className={`text-sm text-neutral-600 ${className}`}>Setting up your profile… This usually takes a few seconds.</p>
  if (query.isError) {
    return <div role="alert" className={`text-sm text-red-600 ${className}`}>
      <p>{getProfileErrorMessage(query.error)}</p>
      <PillButton className="mt-3 min-h-11 px-5" onClick={() => query.refetch()}>Try again</PillButton>
    </div>
  }
  return <p role="status" className={`text-sm text-neutral-600 ${className}`}>Loading your profile…</p>
}
