import { useEffect, useReducer, useRef, useState } from 'react'
import { useCreateSocialPost } from '@/entities/post'
import { composerReducer } from '@/features/create-post/model/composerState'
import { validateMedia } from '@/features/create-post/model/validateMedia'
import { COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE, MEDIA_KINDS, MEDIA_STATUS, POST_MAX_LENGTH, POST_VISIBILITY } from '@/features/create-post/model/constants'
import { getSocialErrorMessage } from '@/entities/post'

// Composer state for a Social Content post (POST /api/v1/posts). The text is required by the
// contract; one image may be attached and is uploaded through a presigned URL when posting.
// Visibility and documents are not part of the contract: every post is public.
export function useCreatePost(user, onSuccess) {
  const [state, dispatch] = useReducer(composerReducer, INITIAL_COMPOSER_STATE)
  const [files, setFiles] = useState([])
  const [visibility, setVisibility] = useState(POST_VISIBILITY.PUBLIC)
  const [error, setError] = useState('')
  const create = useCreateSocialPost()
  const owned = useRef(new Map())
  const submittingRef = useRef(false)
  const controller = useRef(null)

  useEffect(() => {
    const resources = owned.current
    return () => { controller.current?.abort(); resources.forEach(({ url }) => { if (url) URL.revokeObjectURL(url) }) }
  }, [])

  function removeFile(id) {
    const resource = owned.current.get(id)
    if (resource?.url) URL.revokeObjectURL(resource.url)
    owned.current.delete(id)
    setFiles(current => current.filter(item => item.id !== id))
  }

  function addFiles(selected, kind) {
    dispatch({ type: COMPOSER_ACTIONS.EXPAND })
    if (kind !== MEDIA_KINDS.PHOTO) return
    const existing = files.filter(item => item.kind === kind && item.status !== MEDIA_STATUS.ERROR).length
    for (const result of validateMedia(selected, kind, existing)) {
      const id = crypto.randomUUID()
      const url = result.error ? undefined : URL.createObjectURL(result.file)
      owned.current.set(id, { url })
      // Uploaded when the post is published; until then the file is only previewed locally.
      setFiles(current => [...current, { ...result, id, kind, url, progress: 0, status: result.error ? MEDIA_STATUS.ERROR : MEDIA_STATUS.READY }])
    }
  }

  function discard() {
    for (const id of owned.current.keys()) removeFile(id)
    setError('')
    dispatch({ type: COMPOSER_ACTIONS.DISCARD })
  }

  async function submit() {
    const content = state.content.trim()
    if (submittingRef.current || !content || content.length > POST_MAX_LENGTH || files.some(file => file.status !== MEDIA_STATUS.READY)) return
    submittingRef.current = true
    setError('')
    controller.current = new AbortController()
    try {
      await create.mutateAsync({ content, image: files[0]?.file, signal: controller.current.signal })
      for (const id of owned.current.keys()) removeFile(id)
      setFiles([])
      dispatch({ type: COMPOSER_ACTIONS.POSTED })
      onSuccess('Post published.')
    } catch (failure) {
      if (failure?.name !== 'CanceledError' && failure?.name !== 'AbortError') setError(getSocialErrorMessage(failure, 'post'))
    } finally {
      submittingRef.current = false
    }
  }

  return { ...state, files, visibility, setVisibility, dispatch, addFiles, removeFile, discard, submit, submitting: create.isPending, error,
    canPost: Boolean(state.content.trim()) && !files.some(file => file.status !== MEDIA_STATUS.READY),
    requestCancel: () => { if (!submittingRef.current) dispatch({ type: COMPOSER_ACTIONS.CANCEL, hasAttachments: files.length > 0 }) },
  }
}
