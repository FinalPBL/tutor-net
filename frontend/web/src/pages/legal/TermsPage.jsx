import { ROUTES } from '@/shared/config'
import { LegalDocumentPage } from './LegalDocumentPage'

const sections = [
  {
    heading: 'Using TutorNET',
    body: 'TutorNET helps learners discover tutors, share learning requests, and communicate about tutoring. Use the service lawfully and respectfully. Do not impersonate another person, interfere with the service, or attempt to access an account you are not authorized to use.',
  },
  {
    heading: 'Accounts and information',
    body: 'Keep the information you provide accurate and current, and protect your sign-in credentials. You are responsible for activity carried out through your account.',
  },
  {
    heading: 'Profiles and content',
    body: 'You are responsible for information and content you add to your profile, learning requests, posts, comments, and messages. Share only material you have permission to use, and avoid putting passwords, financial details, or other sensitive information in public content.',
  },
  {
    heading: 'Tutor search and arrangements',
    body: 'Search results reflect information available in tutor profiles. A result is not a guarantee of availability, suitability, learning outcomes, or endorsement by TutorNET. Confirm a tutor’s details, fees, and schedule before making an arrangement.',
  },
  {
    heading: 'Respectful communication',
    body: 'Treat other learners and tutors respectfully. Do not use TutorNET to harass, threaten, deceive, spam, or share content that violates another person’s rights or privacy.',
  },
  {
    heading: 'Service availability',
    body: 'Features and information may change or be temporarily unavailable. TutorNET is not a substitute for emergency or professional advice.',
  },
]

export function TermsPage() {
  return <LegalDocumentPage
    title="Terms of Service"
    intro="These terms describe the basic expectations for using TutorNET’s learner and tutor features."
    sections={sections}
    relatedRoute={ROUTES.privacy}
    relatedTitle="Privacy Policy"
  />
}
