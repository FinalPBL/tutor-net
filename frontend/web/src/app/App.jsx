import { RouterProvider } from 'react-router-dom'
import { QueryProvider } from '@/app/providers/QueryProvider'
import { router } from '@/app/router'
import { WebPushStartup } from '@/features/notification-push/model/webPushRuntime'

export default function App() {
  return (
    <QueryProvider>
      <WebPushStartup />
      <RouterProvider router={router} />
    </QueryProvider>
  )
}
