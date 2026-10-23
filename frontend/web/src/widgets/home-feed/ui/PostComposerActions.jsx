import { FileIcon, PlusCircleIcon, PhotoIcon } from '@/shared/ui'
import { ICON_ACTION_CLASS } from '@/shared/ui/interactionTokens'

export function PostComposerActions({ onPhoto, onDocument, onCreateRequest, disabled = false }) {
  const actions = [
    { label: 'Photo', Icon: PhotoIcon, onClick: onPhoto },
    { label: 'Document', Icon: FileIcon, onClick: onDocument },
    ...(onCreateRequest ? [{ label: 'Create request', Icon: PlusCircleIcon, onClick: onCreateRequest }] : []),
  ]
  return (
    <div className="flex shrink-0 items-center gap-1">
      {actions.map(({ label, Icon, onClick }) => (
        <button key={label} type="button" disabled={disabled} aria-label={label} title={label}
          onClick={onClick} className={`${ICON_ACTION_CLASS} text-primary hover:bg-stone-100 disabled:opacity-50`}>
          <Icon className="h-5 w-5 shrink-0" />
        </button>
      ))}
    </div>
  )
}
