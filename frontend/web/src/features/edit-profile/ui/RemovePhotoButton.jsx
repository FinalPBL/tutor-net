import { useState } from 'react'
import { ConfirmDialog, PillButton } from '@/shared/ui'
import { getProfileErrorMessage, useDeleteAvatar } from '@/entities/profile'

// DELETE /api/v1/profiles/me/avatar, after confirmation. Shown only when a photo exists.
export function RemovePhotoButton({ onRemoved, onError }) {
  const [confirming, setConfirming] = useState(false)
  const remove = useDeleteAvatar()
  return <>
    <PillButton className="min-h-11 px-5" disabled={remove.isPending} onClick={() => setConfirming(true)}>{remove.isPending ? 'Removing…' : 'Remove photo'}</PillButton>
    <ConfirmDialog open={confirming} title="Remove your profile photo?" confirmLabel="Remove photo" cancelLabel="Keep photo" onCancel={() => setConfirming(false)}
      onConfirm={() => { setConfirming(false); remove.mutate(undefined, { onSuccess: () => onRemoved?.(), onError: failure => onError?.(getProfileErrorMessage(failure)) }) }} />
  </>
}
