import { CreateOpportunityModal, EditOpportunityModal } from '@/features/create-tutor-request/ui/CreateOpportunityModal'

// Create posts to the Marketplace API (Phase 2B); edit replaces a stored OPEN request with
// PUT /api/v1/opportunities/{id} (Phase 2C.2). `request` is a normalized Marketplace opportunity.
export function CreateTutorRequestModal({ request = null, onClose, onSuccess }) {
  if (request) return <EditOpportunityModal opportunity={request} onClose={onClose} onSuccess={onSuccess} />
  return <CreateOpportunityModal onClose={onClose} onSuccess={onSuccess} />
}
