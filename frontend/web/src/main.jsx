import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/app/index.css'
import App from '@/app/App.jsx'
import { clientTelemetry } from '@/shared/api/client'
import { installGlobalTelemetryHandlers } from '@/shared/observability/clientTelemetry'
import { clearLegacyOnboardingState } from '@/entities/onboarding'

installGlobalTelemetryHandlers(window, clientTelemetry)
// Removes the simulated tutor application left by earlier builds (FIX-12).
clearLegacyOnboardingState()
window.addEventListener('pagehide', () => { void clientTelemetry.flush() })

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
