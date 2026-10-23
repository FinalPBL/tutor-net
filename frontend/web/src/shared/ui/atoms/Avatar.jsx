// eslint-disable-next-line no-unused-vars
import React from 'react'

const SIZES = {
  sm: 'h-8 w-8 text-xs',
  md: 'h-12 w-12 text-base',
  profile: 'h-20 w-20 text-2xl',
  lg: 'h-24 w-24 text-3xl',
};

export function Avatar({ initials, size = 'md', className = '' }) {
  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center rounded-full bg-stone-300 font-semibold text-stone-700 ${SIZES[size]} ${className}`}
    >
      {initials}
    </span>
  );
}