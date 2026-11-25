// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'

export function Badge({ className = '', children }) {
  return (
    <span
      className={`inline-flex items-center rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-medium text-blue-800 ${className}`}
    >
      {children}
    </span>
  );
}