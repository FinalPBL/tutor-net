import { FEED_ENGAGEMENT } from '@/entities/post/model/feedEngagement'
import { FEED_ITEM_TYPES, OPPORTUNITY_STATUS, TEACHING_MODES, DAYS_OF_WEEK, CURRENCIES, RATE_UNITS, LOCATIONS } from '@/shared/constants'

// Local feed content; request contains opportunity data only.
// Engagement is composed separately from feed/social fixtures.
const FEED_CONTENT = [
  {
    id: 'post-1',
    type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: { id: 'mai-tran', name: 'Mai Tran', initials: 'MT', action: 'is looking for a tutor', subtitle: `Parent · ${LOCATIONS.DA_NANG} · 2h` },
    request: {
      title: 'Math Tutor · Grade 8',
      id: 'opportunity-feed-1',
      status: OPPORTUNITY_STATUS.MATCHED,
      subjectId: 'math',
      gradeId: '8',
      location: LOCATIONS.DA_NANG,
      teachingMode: TEACHING_MODES.OFFLINE,
      preferredTimes: [
        { dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:30' },
        { dayOfWeek: DAYS_OF_WEEK.WEDNESDAY, startTime: '18:00', endTime: '19:30' },
        { dayOfWeek: DAYS_OF_WEEK.FRIDAY, startTime: '18:00', endTime: '19:30' },
      ],
      applicantCount: 5,
      rate: { min: 150000, max: 200000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    },
  },
  {
    id: 'post-2',
    type: FEED_ITEM_TYPES.SOCIAL_POST,
    author: { id: 'vinh-tan', name: 'Vinh Tan Huynh', initials: 'VT', subtitle: 'Tutor | 2+ yrs exp | Discuss · 1d' },
    content:
      'An exam-prep tip that works for my Grade 9 learners: start with a mistake journal. After each practice paper, write down why an answer went wrong and solve one similar problem without looking at the solution. A short review of those patterns is often more useful than rushing through another full paper.',
  },
    {
    id: 'post-3',
    type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: { id: 'lan-pham', name: 'Lan Pham', initials: 'LP', action: 'is looking for a tutor', subtitle: `Parent · ${LOCATIONS.DA_NANG} · 5h` },
    request: {
      title: 'English Tutor · Grade 6',
      id: 'opportunity-feed-3',
      status: OPPORTUNITY_STATUS.OPEN,
      subjectId: 'english',
      gradeId: '6',
      location: LOCATIONS.DA_NANG,
      teachingMode: TEACHING_MODES.ONLINE,
      preferredTimes: [
        { dayOfWeek: DAYS_OF_WEEK.SATURDAY, startTime: '09:00', endTime: '10:00' },
        { dayOfWeek: DAYS_OF_WEEK.SUNDAY, startTime: '09:00', endTime: '10:00' },
      ],
      applicantCount: 2,
      rate: { min: 120000, max: 160000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    },
  },
  {
    id: 'post-4',
    type: FEED_ITEM_TYPES.SOCIAL_POST,
    author: { id: 'thu-le', name: 'Thu Le', initials: 'TL', subtitle: 'Tutor | 3+ yrs exp | Discuss · 2d' },
    content: 'How do you explain fractions? I start with equal pieces of paper, then place the same fractions on a number line. Learners can see why two quarters and one half describe the same amount before we introduce the rule. What examples have helped your students?',
  },
  {
    id: 'post-5',
    type: FEED_ITEM_TYPES.SOCIAL_POST,
    author: { id: 'minh-nguyen', name: 'Minh Nguyen', initials: 'MN', subtitle: 'Tutor · Teaching experience · 3d' },
    content: 'After a term of both online and offline teaching, I have found that short check-ins make the biggest difference. Online, I ask learners to explain one step aloud before sharing their screen. In person, I use a quick worked example on paper. Both help me spot confusion early and adjust the lesson.',
  },
  {
    id: 'post-6',
    type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: { name: 'Ha Nguyen', initials: 'HN', action: 'is looking for a tutor', subtitle: `Parent · ${LOCATIONS.DA_NANG} · 1d` },
    request: {
      id: 'opportunity-feed-6',
      title: 'Physics Tutor · Grade 9',
      status: OPPORTUNITY_STATUS.OPEN,
      subjectId: 'physics',
      gradeId: '9',
      location: LOCATIONS.DA_NANG,
      teachingMode: TEACHING_MODES.HYBRID,
      preferredTimes: [{ dayOfWeek: DAYS_OF_WEEK.TUESDAY, startTime: '18:00', endTime: '19:30' }],
      applicantCount: 4,
      rate: { min: 180000, max: 220000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    },
  },
  {
    id: 'post-7',
    type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: { name: 'An Le', initials: 'AL', action: 'is looking for a tutor', subtitle: `Parent · ${LOCATIONS.DA_NANG} · 3h` },
    request: {
      id: 'opportunity-feed-7',
      title: 'Math Tutor · Grade 7',
      status: OPPORTUNITY_STATUS.OPEN,
      subjectId: 'math',
      gradeId: '7',
      location: LOCATIONS.DA_NANG,
      teachingMode: TEACHING_MODES.OFFLINE,
      preferredTimes: [{ dayOfWeek: DAYS_OF_WEEK.THURSDAY, startTime: '17:00', endTime: '18:30' }],
      applicantCount: 1,
      rate: { min: 140000, max: 180000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    },
  },
  {
    id: 'post-sample-learner-request',
    type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: { id: 'demo-learner-001', name: 'Demo Learner', initials: 'DL', action: 'is looking for a tutor', subtitle: `Learner · ${LOCATIONS.DA_NANG} · Just now` },
    request: {
      id: 'opportunity-sample-learner-math-10',
      title: 'Looking for a Math Tutor – Grade 10',
      status: OPPORTUNITY_STATUS.OPEN,
      subjectId: 'math',
      gradeId: '10',
      location: LOCATIONS.DA_NANG,
      teachingMode: TEACHING_MODES.HYBRID,
      preferredTimes: [
        { dayOfWeek: DAYS_OF_WEEK.TUESDAY, startTime: '18:00', endTime: '19:30' },
        { dayOfWeek: DAYS_OF_WEEK.THURSDAY, startTime: '18:00', endTime: '19:30' },
      ],
      applicantCount: 0,
      rate: { min: 180000, max: 220000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
      description: 'Looking for a patient Math tutor to help improve Grade 10 algebra and geometry. Prefer someone with teaching experience and a clear lesson plan.',
      createdBy: 'demo-learner-001',
      createdAt: 1731322800000,
      poster: { id: 'demo-learner-001', name: 'Demo Learner', initials: 'DL', action: 'is looking for a tutor', subtitle: `Learner · ${LOCATIONS.DA_NANG} · Just now` },
    },
  },
]

const FEED_POSTS = FEED_CONTENT.map(post => ({
  ...post,
  author: {
    ...post.author,
    subtitle: [
      post.author.subtitle.split(' · ')[0].split(' | ')[0],
      post.request?.location ?? LOCATIONS.DA_NANG,
      post.author.subtitle.split(' · ').at(-1),
    ].join(' · '),
  },
  engagement: FEED_ENGAGEMENT[post.id],
}))

export const getFeedPosts = () => import.meta.env?.MODE === 'test' ? FEED_POSTS : []
