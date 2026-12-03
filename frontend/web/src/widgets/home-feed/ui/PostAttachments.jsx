import { MEDIA_STATUS } from '@/features/create-post'
import { Chip, CloseIcon } from '@/shared/ui'
import { formatFileSize } from '@/shared/utils'
import { ICON_ACTION_CLASS } from '@/shared/ui/interactionTokens'
import { COMPOSER_TOKENS } from '@/widgets/home-feed/ui/composerTokens'

export function PostAttachments({ attachments, onRemove, disabled = false }) {
  if (!attachments?.length) return null
  return (
    <ul className="flex flex-wrap gap-3" aria-label="Attachments">
      {attachments.map(file => (
        <li key={file.id} className={`relative min-w-0 max-w-full rounded-lg border border-stone-200 p-2 ${file.type.startsWith('image/') ? 'w-full max-w-sm' : ''}`}>
          {file.type.startsWith('image/') && file.url
            ? <img src={file.url} alt={file.name} className={COMPOSER_TOKENS.photo} />
            : <Chip selected={false} onRemove={onRemove && !disabled ? () => onRemove(file.id) : undefined}
                removeClassName={ICON_ACTION_CLASS} removeLabel={'Remove attachment: ' + file.name} value={file.name}>
                {file.url && !onRemove ? <a href={file.url} download={file.name} className="text-primary underline">{file.name}</a> : file.name} · {formatFileSize(file.size)}
              </Chip>}
          {onRemove && file.type.startsWith('image/') && <button type="button" disabled={disabled}
            aria-label={'Remove attachment: ' + file.name} title={'Remove ' + file.name}
            onClick={() => onRemove(file.id)} className={`${ICON_ACTION_CLASS} ${COMPOSER_TOKENS.remove}`}>
            <CloseIcon className="h-4 w-4" />
          </button>}
          <div aria-live="polite" className="mt-1 text-xs text-stone-500">
            {file.status === MEDIA_STATUS.UPLOADING && <><progress max="100" value={file.progress} aria-label={'Uploading ' + file.name} className="w-24" /> {file.progress}%</>}
            {file.error && <p role="alert" className="max-w-48 text-red-700">{file.name}: {file.error}</p>}
          </div>
        </li>
      ))}
    </ul>
  )
}
