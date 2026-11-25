import { useEffect, useReducer, useRef, useState } from 'react'
import { composerReducer } from '@/features/create-post/model/composerState'
import { createPost } from '@/features/create-post/model/createPost'
import { uploadMedia } from '@/features/create-post/api/uploadMedia'
import { validateMedia } from '@/features/create-post/model/validateMedia'
import { COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE, MEDIA_STATUS, POST_VISIBILITY } from '@/features/create-post/model/constants'

export function useCreatePost(user, onSuccess) {
  const [state, dispatch] = useReducer(composerReducer, INITIAL_COMPOSER_STATE)
  const [files, setFiles] = useState([])
  const [visibility, setVisibility] = useState(POST_VISIBILITY.PUBLIC)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const owned = useRef(new Map())
  const submittingRef = useRef(false)

  useEffect(() => {
    const resources = owned.current
    return () => resources.forEach(({ controller, url }) => { controller.abort(); if (url) URL.revokeObjectURL(url) })
  }, [])

  function removeFile(id) {
    const resource = owned.current.get(id)
    resource?.controller.abort()
    if (resource?.url) URL.revokeObjectURL(resource.url)
    owned.current.delete(id)
    setFiles(current => current.filter(item => item.id !== id))
  }

  function addFiles(selected, kind) {
    dispatch({ type: COMPOSER_ACTIONS.EXPAND })
    const existing = files.filter(item => item.kind === kind && item.status !== MEDIA_STATUS.ERROR).length
    for (const result of validateMedia(selected, kind, existing)) {
      const id = crypto.randomUUID()
      const controller = new AbortController()
      const url = result.error ? undefined : URL.createObjectURL(result.file)
      owned.current.set(id, { controller, url })
      const item = { ...result, id, kind, url, progress: 0, status: result.error ? MEDIA_STATUS.ERROR : MEDIA_STATUS.UPLOADING }
      setFiles(current => [...current, item])
      if (result.error) continue
      const update = patch => setFiles(current => current.map(file => file.id === id ? { ...file, ...patch } : file))
      uploadMedia(result.file, { url, signal: controller.signal, onProgress: progress => update({ progress }) })
        .then(attachment => { if (!controller.signal.aborted) update({ attachment, status: MEDIA_STATUS.READY }) })
        .catch(() => { if (!controller.signal.aborted) update({ error: 'Upload failed. Remove the file and try again.', status: MEDIA_STATUS.ERROR }) })
    }
  }

  function discard() {
    for (const id of owned.current.keys()) removeFile(id)
    setError('')
    setVisibility(POST_VISIBILITY.PUBLIC)
    dispatch({ type: COMPOSER_ACTIONS.DISCARD })
  }

  async function submit() {
    if (submittingRef.current || files.some(file => file.status !== MEDIA_STATUS.READY)) return
    submittingRef.current = true
    setSubmitting(true)
    setError('')
    try {
      await createPost(user, { content: state.content, attachments: files.map(file => file.attachment), visibility })
      // Ownership of object URLs transfers to the published feed attachments.
      owned.current.clear()
      setFiles([])
      setVisibility(POST_VISIBILITY.PUBLIC)
      dispatch({ type: COMPOSER_ACTIONS.POSTED })
      onSuccess('Post published.')
    } catch (failure) {
      setError(failure.message || 'Could not publish. Please try again.')
    } finally {
      submittingRef.current = false
      setSubmitting(false)
    }
  }

  return { ...state, files, visibility, setVisibility, dispatch, addFiles, removeFile, discard, submit, submitting, error,
    canPost: Boolean(state.content.trim() || files.length) && !files.some(file => file.status !== MEDIA_STATUS.READY),
    requestCancel: () => { if (!submittingRef.current) dispatch({ type: COMPOSER_ACTIONS.CANCEL, hasAttachments: files.length > 0 }) },
  }
}
