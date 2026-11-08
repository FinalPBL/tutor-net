// eslint-disable-next-line no-unused-vars
import React from 'react'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'

export function PillButton({ variant = 'outline', size = 'sm', className = '', ...props }) {
  return <button type="button" className={getPillButtonClassName({ variant, size, className })} {...props} />
}
