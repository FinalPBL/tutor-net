import { RequestRoleGuard } from '@/features/account-mode/ui/RequestRoleGuard'
import { ROLES } from '@/shared/constants'
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { createBrowserRouter, Navigate } from 'react-router-dom'
import { OnboardingGuard, LearnerCompletionPage, BecomeTutorPage } from '@/pages/onboarding/ui/OnboardingPages'
import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'
import { HomeEntry } from '@/pages/home/ui/HomeEntry'
import { Protected } from '@/app/router/Protected.jsx'
import { LoginPage } from '@/pages/login'
import { RegisterPage } from '@/pages/register'
import { VerifyPage } from '@/pages/verify'
import { TutorProfilePage } from '@/pages/tutor-profile'
import { LearnerProfilePage } from '@/pages/learner-profile'
import { FindRequestsPage } from '@/pages/find-requests'
import { OpportunityDetailPage, OpportunityDetailSkeleton } from '@/pages/opportunity-detail'
import { NotificationsPage } from '@/pages/notifications'
import { MessagingPage } from '@/pages/messaging'
import { MyNetworkPage } from '@/pages/my-network'
import { MyApplicationsPage } from '@/pages/my-applications'
import { MyRequestsPage } from '@/pages/my-requests'
import { getPostsForFeed } from '@/features/feed'
import { PlaceholderPage } from '@/pages/placeholder'
import { NotFoundPage, RouterErrorPage } from '@/pages/router-errors'
import { ROUTES } from '@/shared/config'

const protectedPage = element => <Protected>{element}</Protected>

export const routeConfig = [
  { path: ROUTES.login, element: <LoginPage /> },
  { path: ROUTES.register, element: <RegisterPage /> },
  // Verification routes are public and must not depend on the registration tab's preview
  // state: links are opened from email in a fresh tab, browser or cleared session.
  { path: ROUTES.verify, element: <VerifyPage /> },
  { path: ROUTES.verificationResult, element: <VerifyPage result /> },
  { path: '/onboarding/role', element: <OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard> },
  { path: '/onboarding/profile', element: <OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard> },
  { path: ROUTES.learnerCompletion, element: <OnboardingGuard><LearnerCompletionPage /></OnboardingGuard> },
  { path: ROUTES.findTutors, element: <OnboardingGuard><LearnerActionPage action="find-tutors" /></OnboardingGuard> },
  { path: ROUTES.createLearningRequest, element: <OnboardingGuard><RequestRoleGuard role={ROLES.LEARNER}><LearnerActionPage action="create-request" /></RequestRoleGuard></OnboardingGuard> },
  { path: ROUTES.becomeTutor, element: <OnboardingGuard tutorApplication><BecomeTutorPage /></OnboardingGuard> },
  { path: ROUTES.tutorProfile, element: <TutorProfilePage /> },
  { path: ROUTES.learnerProfile, element: <LearnerProfilePage /> },
  { path: ROUTES.home, element: <HomeEntry />, errorElement: <RouterErrorPage /> },
  { path: ROUTES.findRequests, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><FindRequestsPage /></RequestRoleGuard>) },
  { path: ROUTES.opportunityDetailPattern, loader: async ({ params }) => getPostsForFeed().find(post => post.request?.id === params.opportunityId) ?? null, hydrateFallbackElement: <OpportunityDetailSkeleton />, element: protectedPage(<OpportunityDetailPage />) },
  { path: ROUTES.myApplications, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><MyApplicationsPage /></RequestRoleGuard>) },
  { path: ROUTES.myRequests, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><MyRequestsPage /></RequestRoleGuard>) },
  { path: ROUTES.messaging, element: protectedPage(<MessagingPage />) },
  { path: ROUTES.network, element: protectedPage(<MyNetworkPage />) },
  { path: ROUTES.notifications, element: protectedPage(<NotificationsPage />) },
  { path: ROUTES.me, element: <MyProfilePage /> },
  { path: ROUTES.upgrade, element: protectedPage(<PlaceholderPage title="Upgrade subscription" />) },
  { path: ROUTES.forgotPassword, element: <PlaceholderPage title="Forgot password" /> },
  { path: ROUTES.terms, element: <PlaceholderPage title="Terms of Service" /> },
  { path: ROUTES.privacy, element: <PlaceholderPage title="Privacy Policy" /> },
  { path: '*', element: <NotFoundPage /> },
]

export const router = createBrowserRouter(routeConfig)
