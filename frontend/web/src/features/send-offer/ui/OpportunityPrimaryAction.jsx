import { OpportunityActionButton } from '@/shared/ui'
import { WithdrawOfferButton } from '@/features/send-offer/ui/WithdrawOfferButton'

export function OpportunityPrimaryAction({ action, onApply, onWithdraw, onMessage }) {
  if (action.kind === 'withdraw') return <WithdrawOfferButton action={action} onConfirm={onWithdraw} />
  return <OpportunityActionButton action={action} onApply={action.label === 'Message' ? onMessage : onApply} />
}
