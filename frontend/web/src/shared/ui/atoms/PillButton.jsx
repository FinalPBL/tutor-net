// eslint-disable-next-line no-unused-vars
import React from 'react'
const VARIANTS = {
  outline:
    'border border-primary text-primary hover:bg-primary/5 disabled:border-stone-300 disabled:text-stone-400 disabled:hover:bg-transparent',
  solid:
    'border border-primary bg-primary text-white hover:bg-primary-dark disabled:border-stone-300 disabled:bg-stone-300',
};

const SIZES = {
  xs: 'px-3 py-1 text-xs',
  sm: 'px-3 py-1 text-sm',
  md: 'px-5 py-1.5 text-sm',
};

export function PillButton({ variant = 'outline', size = 'sm', className = '', ...props }) {
  return (
    <button
      type="button"
      className={`rounded-full font-semibold transition-colors disabled:cursor-not-allowed ${VARIANTS[variant]} ${SIZES[size]} ${className}`}
      {...props}
    />
  );
}