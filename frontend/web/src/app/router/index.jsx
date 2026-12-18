import { RequestRoleGuard } from '@/features/account-mode/ui/RequestRoleGuard'
import { ROLES } from '@/shared/constants'
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { createBrowserRouter, Navigate, redirect } from 'react-router-dom'
import { OnboardingGuard, LearnerCompletionPage, BecomeTutorPage } from '@/pages/onboarding/ui/OnboardingPages'
import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'
import { PrivacyPolicyPage, TermsOfServicePage } from '@/pages/legal'
import { HomeEntry } from '@/pages/home/ui/HomeEntry'
import { Protected } from '@/app/router/Protected.jsx'
import { LoginPage } from '@/pages/login'
import { RegisterPage } from '@/pages/register'
import { VerifyPage } from '@/pages/verify'
import { ForgotPasswordPage } from '@/pages/forgot-password'
import { ResetPasswordPage } from '@/pages/reset-password'
import { LearnerProfilePage } from '@/pages/learner-profile'
import { FindRequestsPage } from '@/pages/find-requests'
import { OpportunityDetailPage, OpportunityDetailSkeleton } from '@/pages/opportunity-detail'
import { NotificationsPage } from '@/pages/notifications'
import { AssistantPage } from '@/pages/assistant'
import { MessagingPage } from '@/pages/messaging'
import { MyNetworkPage } from '@/pages/my-network'
import { MySessionsPage } from '@/pages/scheduling'
import { MyApplicationsPage } from '@/pages/my-applications'
import { MyRequestsPage } from '@/pages/my-requests'
import { SubscriptionPage } from '@/pages/subscription'
import { getOpportunity } from '@/entities/opportunity'
import { isLoggedIn } from '@/entities/session'
import { toRemoteOpportunityDetail } from '@/features/feed/model/feedItemMapper'
import { PlaceholderPage } from '@/pages/placeholder'
import { NotFoundPage, OpportunityRouteErrorPage, RouterErrorPage } from '@/pages/router-errors'
import { ROUTES } from '@/shared/config'

const protectedPage = element => <Protected>{element}</Protected>
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

async function loadOpportunityRoute({ params }) {
  if (!isLoggedIn()) {
    const returnTo = ROUTES.opportunityDetail(params.opportunityId)
    throw redirect(`${ROUTES.login}?returnTo=${encodeURIComponent(returnTo)}`)
  }
  let fixture
  if (import.meta.env?.MODE === 'test') {
    const { getPostsForFeed } = await import('@/features/feed')
    fixture = getPostsForFeed().find(post => post.request?.id === params.opportunityId)
    if (!fixture && !UUID.test(params.opportunityId ?? '')) return null
  }
  if (fixture) return fixture
  return toRemoteOpportunityDetail(await getOpportunity(params.opportunityId))
}

export { loadOpportunityRoute }

export const routeConfig = [
  { path: ROUTES.login, element: <LoginPage /> },
  { path: ROUTES.register, element: <RegisterPage /> },
  // Verification routes are public and must not depend on the registration tab's preview
  // state: links are opened from email in a fresh tab, browser or cleared session.
  { path: ROUTES.verify, element: <VerifyPage /> },
  { path: ROUTES.verificationResult, element: <VerifyPage result /> },
  // Staging/local Identity configs send verification and email-change links here.
  { path: '/verify-email', element: <VerifyPage result /> },
  { path: '/auth/verify-email', element: <VerifyPage result /> },
  { path: '/auth/confirm-email-change', element: <VerifyPage result /> },
  { path: '/onboarding/role', element: <OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard> },
  { path: '/onboarding/profile', element: <OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard> },
  { path: ROUTES.learnerCompletion, element: protectedPage(<LearnerCompletionPage />) },
  { path: ROUTES.findTutors, element: protectedPage(<LearnerActionPage action="find-tutors" />) },
  { path: ROUTES.createLearningRequest, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><LearnerActionPage action="create-request" /></RequestRoleGuard>) },
  { path: ROUTES.becomeTutor, element: <OnboardingGuard><BecomeTutorPage /></OnboardingGuard> },
  { path: ROUTES.tutorProfile, loader: () => redirect(ROUTES.becomeTutor) },
  { path: ROUTES.learnerProfile, element: <LearnerProfilePage /> },
  { path: ROUTES.home, element: <HomeEntry />, errorElement: <RouterErrorPage /> },
  { path: ROUTES.findRequests, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><FindRequestsPage /></RequestRoleGuard>) },
  { path: ROUTES.opportunityDetailPattern, loader: loadOpportunityRoute, hydrateFallbackElement: <OpportunityDetailSkeleton />, errorElement: <OpportunityRouteErrorPage />, element: protectedPage(<OpportunityDetailPage />) },
  { path: ROUTES.myApplications, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><MyApplicationsPage /></RequestRoleGuard>) },
  { path: ROUTES.myRequests, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><MyRequestsPage /></RequestRoleGuard>) },
  { path: ROUTES.messaging, element: protectedPage(<MessagingPage />) },
  { path: ROUTES.network, element: protectedPage(<MyNetworkPage />) },
  { path: ROUTES.notifications, element: protectedPage(<NotificationsPage />) },
  { path: ROUTES.sessions, element: protectedPage(<MySessionsPage />) },
  { path: ROUTES.assistant, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><AssistantPage /></RequestRoleGuard>) },
  { path: ROUTES.me, element: protectedPage(<MyProfilePage />) },
  { path: ROUTES.upgrade, element: protectedPage(<SubscriptionPage />) },
  { path: ROUTES.forgotPassword, element: <ForgotPasswordPage /> },
  { path: ROUTES.resetPassword, element: <ResetPasswordPage /> },
  { path: '/auth/reset-password', element: <ResetPasswordPage /> },
  { path: ROUTES.terms, element: <TermsOfServicePage /> },
  { path: ROUTES.privacy, element: <PrivacyPolicyPage /> },
  { path: '*', element: <NotFoundPage /> },
]

export const router = createBrowserRouter(routeConfig)
