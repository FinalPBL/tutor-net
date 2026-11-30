import { CreateOpportunityModal } from '@/features/create-tutor-request/ui/CreateOpportunityModal'
import { EditTutorRequestModal } from '@/features/create-tutor-request/ui/EditTutorRequestModal'

// Creating posts to the Marketplace API (Phase 2B). Editing still works on the existing local
// requests until PUT /api/v1/opportunities/{id} is integrated (out of scope for Phase 2B).
export function CreateTutorRequestModal({ user, request = null, onClose, onSuccess }) {
  if (request) return <EditTutorRequestModal user={user} request={request} onClose={onClose} onSuccess={onSuccess} />
  return <CreateOpportunityModal onClose={onClose} onSuccess={onSuccess} />
}
