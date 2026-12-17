import { ROUTES } from '@/shared/config'
import { LegalDocumentPage } from './LegalDocumentPage'

const sections = [
  {
    heading: 'Information entered in the demo',
    body: 'You may enter account or profile details and information for learning requests, posts, comments, or messages when using the corresponding features.',
  },
  {
    heading: 'Feature use',
    body: 'The application uses information as part of the feature you choose, such as displaying a profile or a post. Available features may change as this academic demo is developed.',
  },
  {
    heading: 'Visibility',
    body: 'Profile details and content added to features such as requests or the feed may be visible to other users. Avoid entering sensitive information in content that could be shown to others.',
  },
  {
    heading: 'Draft status',
    body: 'This draft does not describe data retention, deletion, or sharing practices. Official privacy information is pending.',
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
