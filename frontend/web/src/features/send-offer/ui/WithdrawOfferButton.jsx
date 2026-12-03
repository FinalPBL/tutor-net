import { useState } from 'react'
import { ConfirmDialog } from '@/shared/ui/molecules/ConfirmDialog'
import { OpportunityActionButton } from '@/shared/ui/atoms/OpportunityActionButton'

export function WithdrawOfferButton({ action, onConfirm }) {
  const [isOpen, setIsOpen] = useState(false)

  return (
    <>
      <OpportunityActionButton action={action} onApply={() => setIsOpen(true)} />
      <ConfirmDialog
        open={isOpen}
        title="Withdraw your application?"
        onCancel={() => setIsOpen(false)}
        onConfirm={() => {
          setIsOpen(false)
          onConfirm()
        }}
      />
    </>
  )
}
