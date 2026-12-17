import { ROUTES } from '@/shared/config'
import { LegalDocumentPage } from './LegalDocumentPage'

const sections = [
  {
    heading: 'Information used by TutorNET',
    body: 'TutorNET processes account information such as your name, email address, and account role; profile information such as your bio, location, learner grade, education, tutor skills, rates, and availability; and content you choose to create, including requests, posts, comments, follows, and messages.',
  },
  {
    heading: 'How information is used',
    body: 'This information supports account sign-in, profile management, tutor search, learning requests, the social feed, messaging, and notifications. Information is handled by TutorNET’s API services to provide those features.',
  },
  {
    heading: 'What other people can see',
    body: 'Tutor profile details may appear in search when the profile is visible. Content you publish may be shown to other users through the relevant feed or feature. Direct messages are intended for the participants in that conversation. Do not include sensitive information in content you choose to share.',
  },
  {
    heading: 'Messaging and notifications',
    body: 'When these features are enabled, TutorNET uses Firebase services for direct messaging and push notifications. A push notification token is used to deliver notifications to the browser that registered it.',
  },
  {
    heading: 'Your choices',
    body: 'You can choose what profile information and content to add, and you can update supported profile details in My Profile. You can also control whether your browser receives push notifications through its notification settings.',
  },
]

export function PrivacyPolicyPage() {
  return <LegalDocumentPage
    title="Privacy Policy"
    intro="This page summarizes the information used to provide TutorNET’s current account, learning, social, messaging, and notification features."
    sections={sections}
    relatedRoute={ROUTES.terms}
    relatedTitle="Terms of Service"
  />
}
