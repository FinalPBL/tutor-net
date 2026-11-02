// eslint-disable-next-line no-unused-vars
import React from 'react'
import { createBrowserRouter } from 'react-router-dom'
import { Protected } from '@/app/router/Protected.jsx'
import { LoginPage } from '@/pages/login'
import { RegisterPage } from '@/pages/register'
import { VerifyPage } from '@/pages/verify'
import { TutorProfilePage } from '@/pages/tutor-profile'
import { LearnerProfilePage } from '@/pages/learner-profile'
import { HomePage } from '@/pages/home'
import { FindRequestsPage } from '@/pages/find-requests'
import { OpportunityDetailPage, OpportunityDetailSkeleton } from '@/pages/opportunity-detail'
import { NotificationsPage } from '@/pages/notifications'
import { MessagingPage } from '@/pages/messaging'
import { MyNetworkPage } from '@/pages/my-network'
import { MyApplicationsPage } from '@/pages/my-applications'
import { getPostsForFeed } from '@/features/feed'
import { PlaceholderPage } from '@/pages/placeholder'
import { NotFoundPage, RouterErrorPage } from '@/pages/router-errors'
import { ROUTES } from '@/shared/config'

const protectedPage = element => <Protected>{element}</Protected>

export const routeConfig = [
  { path: ROUTES.login, element: <LoginPage /> },
  { path: ROUTES.register, element: <RegisterPage /> },
  { path: ROUTES.verify, element: <VerifyPage /> },
  { path: ROUTES.tutorProfile, element: <TutorProfilePage /> },
  { path: ROUTES.learnerProfile, element: <LearnerProfilePage /> },
  { path: ROUTES.home, element: protectedPage(<HomePage />), errorElement: <RouterErrorPage /> },
  { path: ROUTES.findRequests, element: protectedPage(<FindRequestsPage />) },
  { path: ROUTES.opportunityDetailPattern, loader: async ({ params }) => getPostsForFeed().find(post => post.request?.id === params.opportunityId) ?? null, hydrateFallbackElement: <OpportunityDetailSkeleton />, element: protectedPage(<OpportunityDetailPage />) },
  { path: ROUTES.myApplications, element: protectedPage(<MyApplicationsPage />) },
  { path: ROUTES.messaging, element: protectedPage(<MessagingPage />) },
  { path: ROUTES.network, element: protectedPage(<MyNetworkPage />) },
  { path: ROUTES.notifications, element: protectedPage(<NotificationsPage />) },
  { path: ROUTES.me, element: protectedPage(<PlaceholderPage title="My Profile" />) },
  { path: ROUTES.upgrade, element: protectedPage(<PlaceholderPage title="Upgrade subscription" />) },
  { path: ROUTES.forgotPassword, element: <PlaceholderPage title="Forgot password" /> },
  { path: ROUTES.terms, element: <PlaceholderPage title="Terms of Service" /> },
  { path: ROUTES.privacy, element: <PlaceholderPage title="Privacy Policy" /> },
  { path: '*', element: <NotFoundPage /> },
]

export const router = createBrowserRouter(routeConfig)
