import { useEffect, useRef, useState } from 'react'

const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png']
const MAX_IMAGE_BYTES = 5 * 1024 * 1024
const IMAGE_ERROR = 'Please choose a JPG or PNG image up to 5 MB.'

// `validate(file)` (optional, async) adds the checks of the service that stores the photo;
// it resolves to '' when the file is acceptable or to the message to show. `onPendingChange`
// reports while a check runs, so the form can wait instead of submitting without the photo.
export function useAvatarUploader(onChange, validate, onPendingChange) {
  const [preview, setPreview] = useState('')
  const [error, setError] = useState('')
  const input = useRef(null)
  const latest = useRef(0)
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview) }, [preview])
  async function handlePhotoChange(event) {
    const target = event.target
    const next = target.files?.[0]
    if (!next) return
    const attempt = ++latest.current
    const reject = message => { setError(message); target.value = '' }
    if (!ALLOWED_IMAGE_TYPES.includes(next.type) || next.size === 0 || next.size > MAX_IMAGE_BYTES) return reject(IMAGE_ERROR)
    let message = ''
    if (validate) {
      onPendingChange?.(true)
      try { message = await validate(next) } finally { if (attempt === latest.current) onPendingChange?.(false) }
    }
    if (attempt !== latest.current) return // a newer file was chosen meanwhile
    if (message) return reject(message)
    setError('')
    onChange(next)
    setPreview(URL.createObjectURL(next))
  }
  return { preview, error, input, handlePhotoChange }
}
