// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Outlet } from 'react-router-dom'
import { ChatDock } from '@/features/chat-dock'

// Every page, plus what lives across pages: the floating chat windows (FIX-30).
export function AppRoot() {
  return <><Outlet /><ChatDock /></>
}
