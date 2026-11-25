import { Dialog } from '@/shared/ui/molecules/Dialog'
import { PillButton } from '@/shared/ui/atoms/PillButton'

export function ConfirmDialog({ open, title, onCancel, onConfirm, confirmLabel = 'Withdraw', cancelLabel = 'Cancel' }) {
  return (
    <Dialog open={open} title={title} onClose={onCancel} size="sm">
      <div className="mt-5 flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:justify-end">
        <PillButton className="min-h-11 px-4" autoFocus onClick={onCancel}>{cancelLabel}</PillButton>
        <PillButton className="min-h-11 px-4" variant="solid" onClick={onConfirm}>{confirmLabel}</PillButton>
      </div>
    </Dialog>
  )
}
