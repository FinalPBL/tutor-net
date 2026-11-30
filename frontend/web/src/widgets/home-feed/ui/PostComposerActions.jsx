import { FileIcon, PlusCircleIcon, PhotoIcon } from '@/shared/ui'
import { ICON_ACTION_CLASS } from '@/shared/ui/interactionTokens'

// `documentNote`: when set, the Document action is shown disabled with that reason.
export function PostComposerActions({ onPhoto, onDocument, onCreateRequest, disabled = false, documentNote }) {
  const actions = [
    { label: 'Photo', Icon: PhotoIcon, onClick: onPhoto },
    { label: 'Document', Icon: FileIcon, onClick: onDocument, unavailable: documentNote },
    ...(onCreateRequest ? [{ label: 'Create request', Icon: PlusCircleIcon, onClick: onCreateRequest }] : []),
  ]
  return (
    <div className="flex shrink-0 items-center gap-1">
      {actions.map(({ label, Icon, onClick, unavailable }) => (
        <button key={label} type="button" disabled={disabled || Boolean(unavailable)} aria-label={unavailable ? `${label} (${unavailable})` : label} title={unavailable ?? label}
          onClick={onClick} className={`${ICON_ACTION_CLASS} text-primary hover:bg-stone-100 disabled:opacity-50`}>
          <Icon className="h-5 w-5 shrink-0" />
        </button>
      ))}
    </div>
  )
}
