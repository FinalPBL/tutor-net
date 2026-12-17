import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { AuthLayout } from '@/widgets/auth-layout'
import { TutorReviewsSection } from '@/entities/review'
import { TutorProfileForm } from '@/features/tutor-profile-setup'

export function TutorProfilePage({ tutorId, learningRelationshipId }) {
  const navigate = useNavigate()
  return (
    <AuthLayout step={3} totalSteps={3} headline={'Help learners understand what makes you a great tutor.'} description={'Add the basics learners need to understand your teaching style.'} footer={'Help learners find the right fit with a clear teaching profile.'}>
      <TutorProfileForm onSuccess={() => navigate(ROUTES.home)} />
      <TutorReviewsSection tutorId={tutorId} learningRelationshipId={learningRelationshipId} />
    </AuthLayout>
  )
}
