// eslint-disable-next-line no-unused-vars
import React from 'react'

const SIZES = {
  sm: 'h-8 w-8 text-xs',
  md: 'h-12 w-12 text-base',
  profile: 'h-20 w-20 text-2xl',
  lg: 'h-24 w-24 text-3xl',
};

export function Avatar({ initials, size = 'md', className = '', userId, name = '', src, onError, onLoad }) {
  const tones = [['#e7e5e4', '#44403c'], ['#dce7e5', '#304b46'], ['#e5e2ed', '#48405e'], ['#ece3d8', '#594737']]
  const tone = userId ? tones[[...userId].reduce((hash, char) => hash + char.charCodeAt(0), 0) % tones.length] : null
  const fallback = initials || name.trim().split(/\s+/).filter(Boolean).slice(0, 2).map(part => [...part][0]).join('') || '?'
  return (
    <span
      style={tone ? { backgroundColor: tone[0], color: tone[1] } : undefined}
      className={`inline-flex shrink-0 overflow-hidden items-center justify-center rounded-full bg-stone-300 font-semibold text-stone-700 ${SIZES[size]} ${className}`}
    >
      {src ? <img src={src} alt={name ? `${name} profile photo` : 'Profile photo'} className="h-full w-full rounded-full object-cover" onError={onError} onLoad={onLoad} /> : fallback}
    </span>
  );
}