// Tutor registration has no Backend yet (BE-012): there is no application to draft, submit or
// review, and the TUTOR role comes only from Identity. Earlier builds kept a simulated tutor
// application in sessionStorage; those keys are removed so no stale state can suggest that an
// application was sent. Nothing here is authentication or authorization.
const LEGACY_KEYS = [
  'tutornet.ui-preview.authenticated-tutor.v1',
  'tutornet.ui-preview.authenticated-tutor.v1.learner',
  'tutornet.ui-preview.authenticated-tutor.v1.tutor',
  'tutornet.ui-preview.onboarding.v2',
  'tutornet.ui-preview.onboarding.v1',
]

export function clearLegacyOnboardingState() {
  try {
    if (typeof sessionStorage === 'undefined') return
    for (const key of LEGACY_KEYS) sessionStorage.removeItem(key)
  } catch { /* Storage unavailable: nothing was stored either. */ }
}

clearLegacyOnboardingState()
