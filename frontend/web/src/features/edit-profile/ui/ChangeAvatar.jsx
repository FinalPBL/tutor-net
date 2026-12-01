import { useRef, useState } from 'react'
import { avatarFileError, getProfileErrorMessage, useUploadAvatar } from '@/entities/profile'
import { Avatar, CameraIcon } from '@/shared/ui'

// Profile photo with a camera button on it (PUT /api/v1/profiles/me/avatar, JPG/PNG ≤ 5 MB).
// The upload refetches GET /profiles/me, so every avatar built from it (navbar, sidebar, cards)
// switches to the new signed link.
export function ChangeAvatar({ initials, name, src, onError, onLoad, onMessage, size = 'profile' }) {
  const input = useRef(null)
  const upload = useUploadAvatar()
  const [busy, setBusy] = useState(false)
  async function choose(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    const problem = await avatarFileError(file)
    if (problem) return onMessage?.({ ok: false, text: problem })
    setBusy(true)
    try { await upload.mutateAsync(file); onMessage?.({ ok: true, text: 'Profile photo updated.' }) } catch (failure) { onMessage?.({ ok: false, text: getProfileErrorMessage(failure) }) } finally { setBusy(false) }
  }
  return <span className="relative inline-flex shrink-0">
    <Avatar initials={initials} name={name} src={src} onError={onError} onLoad={onLoad} size={size} className={busy ? 'opacity-60' : ''} />
    <button type="button" disabled={busy} onClick={() => input.current?.click()} aria-label={busy ? 'Uploading profile photo' : 'Change profile photo'} title="Change profile photo"
      className="absolute -bottom-1 -right-1 inline-flex size-9 items-center justify-center rounded-full border-2 border-white bg-primary text-white shadow hover:bg-primary-dark focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:opacity-60">
      {busy ? <span aria-hidden="true" className="size-4 rounded-full border-2 border-white/40 border-t-white motion-safe:animate-spin" /> : <CameraIcon size="small" />}
    </button>
    <input ref={input} type="file" accept="image/png,image/jpeg" className="sr-only" tabIndex={-1} aria-hidden="true" onChange={choose} />
  </span>
}
