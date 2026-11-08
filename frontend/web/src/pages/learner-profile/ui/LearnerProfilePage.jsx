import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { AuthLayout } from '@/widgets/auth-layout'
import { LearnerProfileForm } from '@/features/learner-profile-setup'

export function LearnerProfilePage() {
  const navigate = useNavigate()
  return (
    <AuthLayout step={3} totalSteps={3} headline={'Tell us what you want to learn.'} description={'We’ll use your interests and learning goals to help you discover tutors that fit your needs.'} footer={'Your preferences help us personalize your learning journey.'}>
      <LearnerProfileForm onSuccess={() => navigate(ROUTES.home)} />
    </AuthLayout>
  )
}
