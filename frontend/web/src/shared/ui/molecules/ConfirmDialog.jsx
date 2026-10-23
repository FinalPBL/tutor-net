import { Dialog } from '@/shared/ui/molecules/Dialog'
import { PillButton } from '@/shared/ui/atoms/PillButton'

export function ConfirmDialog({ open, title, onCancel, onConfirm, confirmLabel = 'Withdraw', cancelLabel = 'Cancel' }) {
  return (
    <Dialog open={open} title={title} onClose={onCancel} size="sm">
      <div className="mt-5 flex justify-end gap-2">
        <PillButton autoFocus onClick={onCancel}>{cancelLabel}</PillButton>
        <PillButton variant="solid" onClick={onConfirm}>{confirmLabel}</PillButton>
      </div>
    </Dialog>
  )
}
