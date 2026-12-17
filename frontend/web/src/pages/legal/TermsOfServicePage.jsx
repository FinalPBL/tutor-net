import { ROUTES } from '@/shared/config'
import { LegalDocumentPage } from './LegalDocumentPage'

const sections = [
  {
    heading: 'Academic demo',
    body: 'TutorNET is an academic demonstration of learner and tutor features. Pages and features may change, be incomplete, or be unavailable.',
  },
  {
    heading: 'Using the demo',
    body: 'Use only an account you are authorized to access. Do not attempt to access another person’s account or disrupt the service.',
  },
  {
    heading: 'Information and content',
    body: 'Information you enter may appear in profile, request, feed, or messaging features. Avoid entering passwords, financial details, or other sensitive personal information.',
  },
  {
    heading: 'Draft status',
    body: 'This page is draft guidance for an academic demo, not final Terms of Service. Official legal text is pending.',
  },
]

export function TermsOfServicePage() {
  return <LegalDocumentPage
    title="Terms of Service"
    intro="Draft notes for using the current TutorNET demo."
    sections={sections}
    relatedRoute={ROUTES.privacy}
    relatedTitle="Privacy Policy"
  />
}
