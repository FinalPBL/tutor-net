import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ROLES } from '@/shared/constants'
import { useRef, useState } from 'react'
import { getCurrentUser } from '@/entities/user'
import { initialsOf, useAvatarImage, useMyProfile } from '@/entities/profile'
import { useCreatePost, COMPOSER_ACTIONS, POST_MAX_LENGTH, POST_VISIBILITY, MEDIA_KINDS, MEDIA_RULES } from '@/features/create-post'
import { canCreateTutorRequest, CreateTutorRequestModal } from '@/features/create-tutor-request'
import { hasLearnerRole, isLoggedIn, useSessionRoles } from '@/entities/session'
import { Avatar, Card, ConfirmDialog, PillButton, TextAreaField } from '@/shared/ui'
import { PostComposerActions } from '@/widgets/home-feed/ui/PostComposerActions'
import { PostAttachments } from '@/widgets/home-feed/ui/PostAttachments'
import { COMPOSER_TOKENS } from '@/widgets/home-feed/ui/composerTokens'

const VISIBILITY_OPTIONS = [
  { value: POST_VISIBILITY.PUBLIC, label: 'Public' },
  { value: POST_VISIBILITY.CONNECTIONS, label: 'Connections' },
]

export function Composer({ user = getCurrentUser(), userInitials = user.initials, onCreateRequest }) {
  const { profile } = useMyProfile()
  const avatar = useAvatarImage(profile)
  const account = useAccountMode()
  // A signed-in account may post requests only when its Identity token has the Learner role.
  const sessionRoles = useSessionRoles()
  const learnerSession = !isLoggedIn() || hasLearnerRole(sessionRoles)
  const [toast, setToast] = useState('')
  const [requestOpen, setRequestOpen] = useState(false)
  const model = useCreatePost(user, setToast)
  const photoRef = useRef(null)
  const documentRef = useRef(null)
  const requestTrigger = useRef(null)
  const expand = () => model.dispatch({ type: COMPOSER_ACTIONS.EXPAND })
  const files = model.files.map(item => ({ ...item, name: item.file.name, type: item.file.type, size: item.file.size }))
  const pick = (event, kind) => {
    model.addFiles(event.target.files, kind)
    event.target.value = ''
  }
  const openRequest = event => {
    requestTrigger.current = event.currentTarget
    if (onCreateRequest) onCreateRequest()
    else setRequestOpen(true)
  }
  const closeRequest = () => {
    setRequestOpen(false)
    requestTrigger.current?.focus()
  }

  return (
    <Card padding="compact">
      <div onKeyDown={event => {
        if (event.key === 'Escape' && model.expanded) { event.preventDefault(); event.stopPropagation(); model.requestCancel() }
      }}>
        <div className="flex min-w-0 items-center gap-2">
          <Avatar initials={initialsOf(profile?.fullName) || userInitials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="sm" />
          {!model.expanded
            ? <button type="button" onFocus={expand} onClick={expand} className="min-w-0 flex-1 min-h-11 rounded-lg border border-stone-200 bg-stone-50 px-3 py-2 text-left text-sm text-stone-500 focus-visible:outline-2 focus-visible:outline-primary">Share what you're thinking…</button>
            : <label className="flex-1 text-right text-xs text-stone-500">Visibility <select aria-label="Post visibility" title="Posts are public; other visibility options aren’t available yet." value={model.visibility} disabled onChange={event => model.setVisibility(event.target.value)} className="rounded-lg border border-stone-200 bg-white p-2 text-sm text-stone-700">{VISIBILITY_OPTIONS.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}</select></label>}
          <PostComposerActions onPhoto={() => photoRef.current.click()} onDocument={() => documentRef.current.click()} documentNote="PDF attachments aren’t available yet"
            onCreateRequest={account.mode === ROLES.LEARNER && canCreateTutorRequest(user) && learnerSession ? openRequest : undefined} disabled={model.submitting} />
        </div>
        <input ref={photoRef} type="file" accept={MEDIA_RULES[MEDIA_KINDS.PHOTO].accept} aria-label="Choose a photo" className="sr-only focus:not-sr-only focus-visible:outline-2 focus-visible:outline-primary" disabled={model.submitting} onChange={event => pick(event, MEDIA_KINDS.PHOTO)} />
        <input ref={documentRef} type="file" multiple accept={MEDIA_RULES[MEDIA_KINDS.DOCUMENT].accept} aria-label="Choose PDF documents" className="sr-only focus:not-sr-only focus-visible:outline-2 focus-visible:outline-primary" disabled={model.submitting} onChange={event => pick(event, MEDIA_KINDS.DOCUMENT)} />
        {model.expanded && <div className="mt-3 space-y-3">
          <TextAreaField id="post-content" label="Your post" autoFocus rows={2} value={model.content} disabled={model.submitting}
            maxLength={POST_MAX_LENGTH} inputClassName={COMPOSER_TOKENS.editor}
            onChange={event => model.dispatch({ type: COMPOSER_ACTIONS.CHANGE, content: event.target.value })} />
          <p className="text-right text-xs text-stone-500">{model.content.length}/{POST_MAX_LENGTH}</p>
          <PostAttachments attachments={files} onRemove={model.removeFile} disabled={model.submitting} />
          <div aria-live="polite">{model.error && <p role="alert" className="text-sm text-red-700">{model.error}</p>}</div>
          <div className="flex flex-wrap items-center justify-end gap-2">
            <PillButton disabled={model.submitting} onClick={model.requestCancel}>Cancel</PillButton>
            {model.files.length > 0 && !model.content.trim() && <p className="mr-auto self-center text-xs text-stone-500">Add some text to post with a photo.</p>}
            {(model.content.trim() || model.files.length > 0) && <PillButton variant="solid" disabled={!model.canPost || model.submitting} onClick={model.submit}>{model.submitting ? 'Posting…' : 'Post'}</PillButton>}
          </div>
        </div>}
      </div>
      <ConfirmDialog open={model.confirmDiscard} title="Discard this post?" confirmLabel="Discard" cancelLabel="Keep editing"
        onCancel={() => model.dispatch({ type: COMPOSER_ACTIONS.KEEP })} onConfirm={model.discard} />
      {requestOpen && <CreateTutorRequestModal user={user} onClose={closeRequest} onSuccess={setToast} />}
      <div role="status" aria-live="polite">{toast && <p className="mt-3 rounded-lg bg-green-50 p-3 text-sm text-green-700">{toast}</p>}</div>
    </Card>
  )
}
