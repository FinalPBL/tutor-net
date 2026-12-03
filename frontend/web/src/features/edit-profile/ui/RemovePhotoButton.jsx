import { useState } from 'react'
import { ConfirmDialog, ProfileButton } from '@/shared/ui'
import { getProfileErrorMessage, useDeleteAvatar } from '@/entities/profile'

// DELETE /api/v1/profiles/me/avatar, after confirmation. Shown only when a photo exists.
export function RemovePhotoButton({ onRemoved, onError }) {
  const [confirming, setConfirming] = useState(false)
  const remove = useDeleteAvatar()
  return <>
    <ProfileButton disabled={remove.isPending} onClick={() => setConfirming(true)}>{remove.isPending ? 'Removing…' : 'Remove photo'}</ProfileButton>
    <ConfirmDialog buttonComponent={ProfileButton} open={confirming} title="Remove your profile photo?" confirmLabel="Remove photo" cancelLabel="Keep photo" onCancel={() => setConfirming(false)}
      onConfirm={() => { setConfirming(false); remove.mutate(undefined, { onSuccess: () => onRemoved?.(), onError: failure => onError?.(getProfileErrorMessage(failure)) }) }} />
  </>
}
