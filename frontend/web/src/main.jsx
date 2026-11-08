import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@/app/index.css'
import App from '@/app/App.jsx'
import { clientTelemetry } from '@/shared/api/client'
import { installGlobalTelemetryHandlers } from '@/shared/observability/clientTelemetry'

installGlobalTelemetryHandlers(window, clientTelemetry)
window.addEventListener('pagehide', () => { void clientTelemetry.flush() })

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
