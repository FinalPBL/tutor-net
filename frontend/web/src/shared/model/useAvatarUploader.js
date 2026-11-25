import { useEffect, useRef, useState } from 'react'

const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png']
const MAX_IMAGE_BYTES = 5 * 1024 * 1024
const IMAGE_ERROR = 'Please choose a JPG or PNG image up to 5 MB.'

export function useAvatarUploader(onChange) {
  const [preview, setPreview] = useState('')
  const [error, setError] = useState('')
  const input = useRef(null)
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview) }, [preview])
  function handlePhotoChange(event) {
    const next = event.target.files?.[0]
    if (!next) return
    if (!ALLOWED_IMAGE_TYPES.includes(next.type) || next.size > MAX_IMAGE_BYTES) {
      setError(IMAGE_ERROR)
      event.target.value = ''
      return
    }
    setError('')
    onChange(next)
    setPreview(URL.createObjectURL(next))
  }
  return { preview, error, input, handlePhotoChange }
}
