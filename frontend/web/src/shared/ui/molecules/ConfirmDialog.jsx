import { Dialog } from '@/shared/ui/molecules/Dialog'
import { PillButton } from '@/shared/ui/atoms/PillButton'

export function ConfirmDialog({ open, title, onCancel, onConfirm, confirmLabel = 'Withdraw', cancelLabel = 'Cancel', buttonComponent: Button = PillButton }) {
  return (
    <Dialog open={open} title={title} onClose={onCancel} size="sm">
      <div className="mt-5 flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:justify-end">
        <Button autoFocus onClick={onCancel}>{cancelLabel}</Button>
        <Button variant="solid" onClick={onConfirm}>{confirmLabel}</Button>
      </div>
    </Dialog>
  )
}
