import { RequestRoleGuard } from '@/features/account-mode/ui/RequestRoleGuard'
import { ROLES } from '@/shared/constants'
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { createBrowserRouter, Navigate } from 'react-router-dom'
import { OnboardingGuard, LearnerCompletionPage, BecomeTutorPage } from '@/pages/onboarding/ui/OnboardingPages'
import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'
import { HomeEntry } from '@/pages/home/ui/HomeEntry'
import { Protected, UserWorkspace } from '@/app/router/Protected.jsx'
import { LoginPage } from '@/pages/login'
import { RegisterPage } from '@/pages/register'
import { VerifyPage } from '@/pages/verify'
import { ForgotPasswordPage } from '@/pages/forgot-password'
import { ResetPasswordPage } from '@/pages/reset-password'
import { TutorProfilePage } from '@/pages/tutor-profile'
import { LearnerProfilePage } from '@/pages/learner-profile'
import { FindRequestsPage } from '@/pages/find-requests'
import { OpportunityDetailEntry, OpportunityDetailSkeleton, isMarketplaceId } from '@/pages/opportunity-detail'
import { NotificationsPage } from '@/pages/notifications'
import { MessagingPage } from '@/pages/messaging'
import { MyNetworkPage } from '@/pages/my-network'
import { MyApplicationsPage } from '@/pages/my-applications'
import { MyRequestsPage } from '@/pages/my-requests'
import { LearningWorkspacePage } from '@/pages/learning-workspace'
import { PublicTutorProfilePage } from '@/pages/public-tutor-profile'
import { PublicLearnerProfilePage } from '@/pages/public-learner-profile'
import { AdminGuard, AdminUsersPage, AdminUserDetailPage, AdminRolesPage, AdminTutorsPage, AdminTutorDetailPage, AdminCertificatesPage, AdminCatalogPage, AdminModerationPage } from '@/pages/admin'
import { AdminLayout } from '@/widgets/admin-layout'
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
  // Approved local config sends verification links to /verify-email (same result page).
  { path: '/verify-email', element: <VerifyPage result /> },
  { path: '/onboarding/role', element: <UserWorkspace><OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard></UserWorkspace> },
  { path: '/onboarding/profile', element: <UserWorkspace><OnboardingGuard><Navigate to={ROUTES.home} replace /></OnboardingGuard></UserWorkspace> },
  { path: ROUTES.learnerCompletion, element: protectedPage(<LearnerCompletionPage />) },
  { path: ROUTES.findTutors, element: protectedPage(<LearnerActionPage action="find-tutors" />) },
  { path: ROUTES.createLearningRequest, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><LearnerActionPage action="create-request" /></RequestRoleGuard>) },
  { path: ROUTES.becomeTutor, element: <UserWorkspace><OnboardingGuard><BecomeTutorPage /></OnboardingGuard></UserWorkspace> },
  { path: ROUTES.tutorProfile, element: <UserWorkspace><TutorProfilePage /></UserWorkspace> },
  { path: ROUTES.learnerProfile, element: <UserWorkspace><LearnerProfilePage /></UserWorkspace> },
  { path: ROUTES.home, element: <UserWorkspace><HomeEntry /></UserWorkspace>, errorElement: <RouterErrorPage /> },
  { path: ROUTES.findRequests, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><FindRequestsPage /></RequestRoleGuard>) },
  // Marketplace requests have UUID ids (real API); the remaining mock feed items keep the legacy page.
  { path: ROUTES.opportunityDetailPattern, loader: async ({ params }) => (isMarketplaceId(params.opportunityId) ? null : getPostsForFeed().find(post => post.request?.id === params.opportunityId) ?? null), hydrateFallbackElement: <OpportunityDetailSkeleton />, element: protectedPage(<OpportunityDetailEntry />) },
  { path: ROUTES.myApplications, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><MyApplicationsPage /></RequestRoleGuard>) },
  { path: ROUTES.myRequests, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><MyRequestsPage /></RequestRoleGuard>) },
  // Learning workspaces (GET /learning-relationships/mine) by active mode; ADMIN is sent to /admin.
  { path: ROUTES.myLearning, element: protectedPage(<RequestRoleGuard role={ROLES.LEARNER}><LearningWorkspacePage key="learner" role="learner" /></RequestRoleGuard>) },
  { path: ROUTES.myTeaching, element: protectedPage(<RequestRoleGuard role={ROLES.TUTOR}><LearningWorkspacePage key="tutor" role="tutor" /></RequestRoleGuard>) },
  { path: ROUTES.messaging, element: protectedPage(<MessagingPage />) },
  { path: ROUTES.network, element: protectedPage(<MyNetworkPage />) },
  { path: ROUTES.notifications, element: protectedPage(<NotificationsPage />) },
  { path: ROUTES.me, element: protectedPage(<MyProfilePage />) },
  // Admin dashboard: ADMIN role from the Identity token (UI gate; each service authorizes the API).
  { path: ROUTES.admin.root, element: <AdminGuard><AdminLayout /></AdminGuard>, errorElement: <RouterErrorPage />, children: [
    { index: true, element: <Navigate to={ROUTES.admin.users} replace /> },
    { path: 'users', element: <AdminUsersPage /> },
    { path: 'users/:userId', element: <AdminUserDetailPage /> },
    { path: 'roles', element: <AdminRolesPage /> },
    { path: 'tutors', element: <AdminTutorsPage /> },
    { path: 'tutors/:userId', element: <AdminTutorDetailPage /> },
    { path: 'certificates', element: <AdminCertificatesPage /> },
    { path: 'subjects', element: <AdminCatalogPage key="subjects" kind="subjects" /> },
    { path: 'grades', element: <AdminCatalogPage key="grades" kind="grades" /> },
    { path: 'skills', element: <AdminCatalogPage key="skills" kind="skills" /> },
    { path: 'moderation', element: <AdminModerationPage /> },
  ] },
  { path: ROUTES.publicLearnerPattern, element: protectedPage(<PublicLearnerProfilePage />) },
  { path: ROUTES.publicTutorPattern, element: protectedPage(<PublicTutorProfilePage />) },
  { path: ROUTES.upgrade, element: protectedPage(<PlaceholderPage title="Upgrade subscription" />) },
  { path: ROUTES.forgotPassword, element: <ForgotPasswordPage /> },
  { path: ROUTES.resetPassword, element: <ResetPasswordPage /> },
  { path: ROUTES.terms, element: <PlaceholderPage title="Terms of Service" /> },
  { path: ROUTES.privacy, element: <PlaceholderPage title="Privacy Policy" /> },
  { path: '*', element: <NotFoundPage /> },
]

export const router = createBrowserRouter(routeConfig)
